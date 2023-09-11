package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.TotalCashBalanceProfile;
import com.transferwise.autotransfer.util.TotalCashBalanceProfileComparator;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import ee.tw.rate.core.SimpleRateClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
public class ExcessMoneyConditionService {

    private final ProfileClient profileClient;
    private final BalanceClient balanceClient;
    private final SimpleRateClient rateClient;
    private final FeatureServiceClient featureServiceClient;
    private final AsiaGatewayClient asiaGatewayClient;
    private final Collection<ExcessMoneyRefundRule> excessMoneyConfigs;

    private static final String CHECK_DUPLICATE_PROFILES_FEATURE = "sgd_include_duplicate_profiles_for_holding_limit";
    public static final Set<String> CUMULATIVE_AGGREGATION_PARTNERS = Set.of("tigerbrokers-cards");

    public boolean isApplicable(Profile profile, Country country) {
        return excessMoneyConfigs.stream()
            .filter(c -> c.getProfileCountry() == country)
            .anyMatch(isApplicableForProfile(profile));
    }

    public boolean hasExcessMoney(Long profileId) {
        return !getExcessMoneyList(profileId).isEmpty();
    }

    public List<ExcessMoney> getExcessMoneyList(Long profileId) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return excessMoneyConfigs.stream()
                .filter(isApplicableForProfile(profile))
                .findFirst()
                .map(config -> getExcessMoneyList(config, profile)).orElse(List.of());
        } catch (Exception ex) {
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return List.of();
        }
    }

    public List<ExcessMoney> getExcessMoneyList(Long profileId, SiteCurrency depositCurrency) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return excessMoneyConfigs.stream()
                .filter(isApplicableForProfile(profile))
                .findFirst()
                .map(config -> getExcessMoneyList(config, profile, depositCurrency)).orElse(List.of());
        } catch (Exception ex) {
            // todo: Should likely move this to reliable kafka to tw-task consumer & not swallow this error here
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return List.of();
        }
    }


    private Predicate<ExcessMoneyRefundRule> isApplicableForProfile(Profile profile) {
        return (config) ->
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

    private BigDecimal getTotalCashBalanceAboveLimit(List<TotalCashBalanceProfile> cashBalances, BigDecimal limitAmount) {
        return cashBalances.stream()
            .map(TotalCashBalanceProfile::getBalance)
            .map(MoneyValue::getValue).reduce(BigDecimal.ZERO, BigDecimal::add).subtract(limitAmount);
    }

    private List<ExcessMoney> calculateExcessMoney(ExcessMoneyRefundRule config, List<TotalCashBalanceProfile> cashBalances, BigDecimal amountToReduce) {
        List<ExcessMoney> deductions = new LinkedList<>();
        int profileIndex = 0;
        while (amountToReduce.compareTo(BigDecimal.ZERO) > 0 && profileIndex < cashBalances.size()) {
            Profile profile = cashBalances.get(profileIndex).getProfile();
            BigDecimal excessMoneyValue = amountToReduce.compareTo(cashBalances.get(profileIndex).getBalance().getValue()) < 0 ?
                amountToReduce : cashBalances.get(profileIndex).getBalance().getValue();

            amountToReduce = amountToReduce.subtract(excessMoneyValue);

            deductions.add(
                new ExcessMoney(
                    config,
                    new MoneyValue(
                        excessMoneyValue,
                        config.getLimitCurrency()),
                    profile));
            profileIndex++;
            log.info("[EXCESS MONEY] Must deduct {} {} from profile {}", excessMoneyValue, config.getLimitCurrency(), profile.getId());
        }
        return deductions;
    }

    private List<PersonalProfile> getDuplicateProfiles(PersonalProfile profile, ExcessMoneyRefundRule config) {
        List<PersonalProfile> personalProfiles = profileClient.getDuplicatesForProfile(profile.getId()).stream()
            .filter(p -> Objects.equals(config.getProfileCountry().countryISO3code(), p.getAddress().getCountryIso3Code())
                && isApplicableBasedOnFeatureLock(config, p.getId())
                && p.getType() == ProfileType.PERSONAL)
            .map(PersonalProfile.class::cast).collect(Collectors.toList())
            .stream().filter(p -> profile.getFirstName().equals(p.getFirstName())
                && profile.getLastName().equals(p.getLastName()))
            .collect(Collectors.toList());
        personalProfiles.add(profile);
        return personalProfiles;
    }

    private List<TotalCashBalanceProfile> getCashBalancesSortedByNonPartnerThenAmount(List<PersonalProfile> profiles, SiteCurrency baseCurrency) {
        return profiles.stream()
            .map(p -> new TotalCashBalanceProfile(p,
                getTotalCashBalanceValue(p.getId(), baseCurrency).orElse(new MoneyValue(BigDecimal.ZERO, baseCurrency)),
                asiaGatewayClient.getExcessMoneyAccount(p.getId()),
                p.getCreatorClientId() != null && CUMULATIVE_AGGREGATION_PARTNERS.contains(p.getCreatorClientId())))
            .sorted(new TotalCashBalanceProfileComparator())
            .collect(Collectors.toList());
    }

    private boolean assignCheckDuplicateProfileFeature(Profile profile) {
        if (profile.getAddress().getCountryIso3Code().equals(Country.SG.countryISO3code())) {
            return featureServiceClient.assignForProfile(CHECK_DUPLICATE_PROFILES_FEATURE, profile.getId());
        }
        return false;
    }

    private List<ExcessMoney> getExcessMoneyList(ExcessMoneyRefundRule config, Profile profile, SiteCurrency depositCurrency) {
        if (config.isCheckDuplicatePartnerPersonalProfiles()
            && assignCheckDuplicateProfileFeature(profile)
            && profile instanceof PersonalProfile) {
            List<PersonalProfile> duplicateProfiles = getDuplicateProfiles((PersonalProfile) profile, config);
            // Check that at least one profile is a partner
            if (duplicateProfiles.stream().anyMatch(p -> featureServiceClient.isEnabledForProfile(CHECK_DUPLICATE_PROFILES_FEATURE, p.getId()) ||
                (p.getCreatorClientId() != null && CUMULATIVE_AGGREGATION_PARTNERS.contains(p.getCreatorClientId())))) {
                List<TotalCashBalanceProfile> totalCashBalances = getCashBalancesSortedByNonPartnerThenAmount(duplicateProfiles, config.getLimitCurrency());
                BigDecimal totalAboveLimit = getTotalCashBalanceAboveLimit(totalCashBalances, config.getLimitAmount());

                if (totalAboveLimit.compareTo(BigDecimal.ZERO) <= 0) {
                    return List.of();
                }
                log.info("[EXCESS MONEY] Profile {} is above limit by {} {}", profile.getId(), totalAboveLimit, config.getLimitCurrency());
                return calculateExcessMoney(config, totalCashBalances, totalAboveLimit);
            }
        }

        Optional<ExcessMoney> excessMoneyInLimitCurrencyOptional = getExcessMoneyInLimitCurrency(config, profile);
        if (excessMoneyInLimitCurrencyOptional.isEmpty()) {
            return List.of();
        }

        BigDecimal excessMoney = excessMoneyInLimitCurrencyOptional.get().getExcessAmount().getValue();
        BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(getRate(config.getLimitCurrency(), depositCurrency));

        return List.of(new ExcessMoney(config, new MoneyValue(excessMoneyInDepositCurrency, depositCurrency), profile));
    }

    private List<ExcessMoney> getExcessMoneyList(ExcessMoneyRefundRule config, Profile profile) {
        Optional<ExcessMoney> excessMoneyInLimitCurrencyOptional = getExcessMoneyInLimitCurrency(config, profile);

        return excessMoneyInLimitCurrencyOptional.map(List::of).orElseGet(List::of);

    }

    public Optional<ExcessMoney> getExcessMoneyInLimitCurrency(ExcessMoneyRefundRule config, Profile profile) {
        var totalCashBalanceValueOptional = getTotalCashBalanceValue(profile.getId(), config.getLimitCurrency());

        if (totalCashBalanceValueOptional.isEmpty()) {
            return Optional.empty();
        }

        MoneyValue totalCashBalanceValue = totalCashBalanceValueOptional.get();
        log.info("[EXCESS MONEY] Total balance for profile={} is={} {}", profile.getId(), totalCashBalanceValue.getValue(), totalCashBalanceValue.getCurrency());

        if (totalCashBalanceValue.getValue().compareTo(config.getLimitAmount()) <= 0) {
            return Optional.empty();
        }

        BigDecimal excessMoney = totalCashBalanceValue.getValue().subtract(config.getTargetBalanceAmountAfterExcessRefund());
        return Optional.of(new ExcessMoney(config, new MoneyValue(excessMoney, config.getLimitCurrency()), profile));
    }

    private Optional<MoneyValue> getTotalCashBalanceValue(Long profileId, SiteCurrency cumulativeCurrency) {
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
