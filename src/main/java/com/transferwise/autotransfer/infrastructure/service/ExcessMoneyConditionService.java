package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.query.GetAvailableFundsQuery;
import com.wise.balance.interfaces.response.AvailableFundsResponse;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import ee.tw.rate.core.SimpleRateClient;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
public class ExcessMoneyConditionService {

    @Qualifier("non-cached")
    private final ProfileClient profileClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final SimpleRateClient rateClient;
    private final FeatureServiceClient featureServiceClient;
    private final Collection<ExcessMoneyRefundRule> excessMoneyConfigs;

    public static final Set<String> CUMULATIVE_AGGREGATION_PARTNERS = Set.of("tigerbrokers-cards");

    public boolean isApplicable(Profile profile, Country country) {
        return excessMoneyConfigs.stream()
            .filter(c -> c.getProfileCountry() == country)
            .anyMatch(isApplicableForProfile(profile));
    }

    public boolean hasExcessMoney(Long profileId) {
        return getExcessMoney(profileId).isPresent();
    }

    public Optional<ExcessMoney> getExcessMoney(Long profileId) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return excessMoneyConfigs.stream()
                    .filter(isApplicableForProfile(profile))
                    .findFirst().flatMap(config -> getExcessMoney(config, profile));
        } catch (Exception ex) {
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    public Optional<ExcessMoney> getExcessMoney(Long profileId, SiteCurrency depositCurrency) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return excessMoneyConfigs.stream()
                    .filter(isApplicableForProfile(profile))
                    .findFirst()
                    .flatMap(config -> getExcessMoney(config, profile, depositCurrency));
        } catch (Exception ex) {
            // todo: Should likely move this to reliable kafka to tw-task consumer & not swallow this error here
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    public Predicate<ExcessMoneyRefundRule> isApplicableForProfile(Profile profile) {
        return config ->
            profile.getAddress() != null
                && config.getProfileCountry().countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code())
                && config.getProfileTypes().contains(profile.getType())
                && isApplicableBasedOnFeatureLock(config, profile.getId());
    }

    private boolean isApplicableBasedOnFeatureLock(ExcessMoneyRefundRule refundRule, Long profileId) {
        if (refundRule.getExcludeProfilesWithFeature().isPresent() &&
            isFeatureEnabledForProfile(refundRule.getExcludeProfilesWithFeature().get(), profileId)) {
            return false;
        }

        if (refundRule.getIncludeProfilesWithFeature().isPresent()) {
            return isFeatureEnabledForProfile(refundRule.getIncludeProfilesWithFeature().get(), profileId);
        }

        return true;
    }

    private List<PersonalProfile> getDuplicateProfiles(PersonalProfile profile, ExcessMoneyRefundRule config) {
        return profileClient.getDuplicatesForProfile(profile.getId()).stream()
            .filter(p ->
                p.getAddress() != null
                    && Objects.equals(config.getProfileCountry().countryISO3code(), p.getAddress().getCountryIso3Code())
                    && isApplicableBasedOnFeatureLock(config, p.getId()))
            .map(PersonalProfile.class::cast)
            .collect(Collectors.toList());
    }

    private Optional<BigDecimal> getSmallestNonPartnerBalanceAmount(List<PersonalProfile> duplicateProfiles, ExcessMoneyRefundRule config) {
        return duplicateProfiles.stream()
            .filter(p -> p.getCreatorClientId() == null ||
                (p.getCreatorClientId() != null && !CUMULATIVE_AGGREGATION_PARTNERS.contains(p.getCreatorClientId())))
            .map(p -> getTotalCashBalanceValue(p.getId(), config.getLimitCurrency()))
            .flatMap(Optional::stream)
            .map(MoneyValue::getValue)
            .min(Comparator.naturalOrder());
    }

    private Optional<BigDecimal> getPartnerProfileBalanceAmount(List<PersonalProfile> duplicateProfiles, ExcessMoneyRefundRule config) {
        Optional<PersonalProfile> partnerProfile =  duplicateProfiles.stream()
            .filter(p -> p.getCreatorClientId() !=null && CUMULATIVE_AGGREGATION_PARTNERS.contains(p.getCreatorClientId()))
            .findFirst();

      return partnerProfile.flatMap(personalProfile ->
          getTotalCashBalanceValue(personalProfile.getId(), config.getLimitCurrency()).map(MoneyValue::getValue));
    }

    private Optional<ExcessMoney> getExcessMoney(ExcessMoneyRefundRule config, Profile profile, SiteCurrency depositCurrency) {
        if (config.isCheckDuplicatePartnerPersonalProfiles()
            && profile instanceof PersonalProfile personalProfile) {
            List<PersonalProfile> duplicateProfiles = getDuplicateProfiles(personalProfile, config);
            if (!duplicateProfiles.isEmpty()) {
                log.info("[EXCESS MONEY] For profile {} found duplicate profiles {}", profile.getId(),
                    duplicateProfiles.stream().map(Profile::getId).map(Object::toString).collect(Collectors.joining(",")));
                Optional<BigDecimal> balanceAmount = getTotalCashBalanceValue(profile.getId(), config.getLimitCurrency())
                    .map(MoneyValue::getValue);

                Optional<BigDecimal> duplicateProfileBalanceAmount =
                    profile.getCreatorClientId() != null && CUMULATIVE_AGGREGATION_PARTNERS.contains(profile.getCreatorClientId())
                        ? getSmallestNonPartnerBalanceAmount(duplicateProfiles, config)
                        : getPartnerProfileBalanceAmount(duplicateProfiles, config);

                if (duplicateProfileBalanceAmount.isPresent()) {

                    BigDecimal totalCashBalance = balanceAmount.orElse(BigDecimal.ZERO).add(duplicateProfileBalanceAmount.orElse(BigDecimal.ZERO));

                    if (totalCashBalance.compareTo(config.getLimitAmount(profile)) <= 0) {
                        return Optional.empty();
                    }

                    BigDecimal excessMoney = totalCashBalance.subtract(config.getTargetBalanceAmountAfterExcessRefund(profile));

                    BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(getRate(config.getLimitCurrency(), depositCurrency));

                    log.info("[EXCESS MONEY] Excess money of {} {} for profile {} created with aggregated balance", excessMoneyInDepositCurrency, depositCurrency, profile.getId());

                    //TODO: Turn on excess money aggregation refunds after testing
                }
            }
        }

        Optional<ExcessMoney> excessMoneyInLimitCurrencyOptional = getExcessMoneyInLimitCurrency(config, profile);
        if (excessMoneyInLimitCurrencyOptional.isEmpty()) {
            return Optional.empty();
        }

        BigDecimal excessMoney = excessMoneyInLimitCurrencyOptional.get().getExcessAmount().getValue();
        BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(getRate(config.getLimitCurrency(), depositCurrency));

        return Optional.of(new ExcessMoney(config, new MoneyValue(excessMoneyInDepositCurrency, depositCurrency),
            excessMoneyInLimitCurrencyOptional.get().getExcessAmountInLimitCurrency(), profile));
    }

    private Optional<ExcessMoney> getExcessMoney(ExcessMoneyRefundRule config, Profile profile) {
        return getExcessMoneyInLimitCurrency(config, profile);
    }

    public Optional<ExcessMoney> getExcessMoneyInLimitCurrency(ExcessMoneyRefundRule config, Profile profile) {
        var totalCashBalanceValueOptional = getTotalCashBalanceValue(profile.getId(), config.getLimitCurrency());

        if (totalCashBalanceValueOptional.isEmpty()) {
            return Optional.empty();
        }

        MoneyValue totalCashBalanceValue = totalCashBalanceValueOptional.get();
        log.info("[EXCESS MONEY] Total balance for profile={} is={} {}", profile.getId(), totalCashBalanceValue.getValue(), totalCashBalanceValue.getCurrency());

        if (totalCashBalanceValue.getValue().compareTo(config.getLimitAmount(profile)) <= 0) {
            return Optional.empty();
        }

        BigDecimal excessMoney = totalCashBalanceValue.getValue().subtract(config.getTargetBalanceAmountAfterExcessRefund(profile));
        return Optional.of(new ExcessMoney(config, new MoneyValue(excessMoney, config.getLimitCurrency()), new MoneyValue(excessMoney, config.getLimitCurrency()), profile));
    }

    public Optional<MoneyValue> getTotalAvailableFundsInCurrency(Long profileId, SiteCurrency currency) {
        GetAvailableFundsQuery query = GetAvailableFundsQuery.builder()
            .currency(currency)
            .allowOtherCurrencies(true)
            .ignoreConversionFees(true)
            .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
            .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .build();

        AvailableFundsResponse availableFunds = balanceClient.getAvailableFunds(profileId, query);

        return availableFunds == null ? Optional.empty() : Optional.of(availableFunds.getAmount());
    }

    public Optional<MoneyValue> getTotalCashBalanceValue(Long profileId, SiteCurrency cumulativeCurrency) {
        BalancesQuery query = BalancesQuery.builder()
            .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .build();
        return getQueriedCashBalanceValue(profileId, cumulativeCurrency, query);
    }

    private Optional<MoneyValue> getQueriedCashBalanceValue(Long profileId, SiteCurrency cumulativeCurrency, BalancesQuery query) {
        var balanceResponse = balanceClient.getProfileBalances(profileId, query);

        if (balanceResponse.isEmpty()) {
            return Optional.empty();
        }

        var balanceList = balanceResponse.stream()
            .filter(balance -> InvestmentStateValue.NOT_INVESTED.name().equals(balance.getInvestmentState()))
            .map(balance -> new MoneyValue(balance.getAmount().getValue(), balance.getAmount().getCurrency()))
            .collect(Collectors.toList());

        return calculateBalance(balanceList, cumulativeCurrency);
    }

    private Optional<MoneyValue> calculateBalance(List<MoneyValue> balanceList, SiteCurrency cumulativeCurrency) {
        BigDecimal totalBalance = balanceList
            .stream()
            .map(moneyValue ->
                moneyValue.getValue().multiply(getRate(moneyValue.getCurrency(), cumulativeCurrency))
            )
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        return Optional.of(new MoneyValue(totalBalance, cumulativeCurrency));
    }

    private BigDecimal getRate(SiteCurrency fromCcy, SiteCurrency toCcy) {
        try {
            return BigDecimal.valueOf(rateClient.getRate(fromCcy, toCcy).getValue());
        } catch (Exception ex) {
            throw new RuntimeException("Error fetching rate", ex);
        }
    }

    private boolean isFeatureEnabledForProfile(String featureName, Long profileId) {
        try {
            return featureServiceClient.isEnabledForProfile(featureName, profileId);
        } catch (Exception ex) {
            log.error("Error getting feature assignment for feature={} and profile={}. Returning not assigned.", featureName, profileId, ex);
            return false;
        }
    }
}
