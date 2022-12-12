package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import ee.tw.rate.core.SimpleRateClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
public class ExcessMoneyConditionService {

    private final ProfileClient profileClient;
    private final BalanceClient balanceClient;
    private final SimpleRateClient rateClient;
    private final FeatureServiceClient featureServiceClient;
    private final Collection<ExcessMoneyRefundRule> excessMoneyConfigs;

    private static final String INCLUDE_JARS_IN_LIMIT = "sgd_myr_include_jars_limits";

    public boolean isApplicable(Profile profile, Country country) {
        return excessMoneyConfigs.stream()
            .filter(c -> c.getProfileCountry() == country)
            .anyMatch(isApplicableForProfile(profile));
    }

    public Optional<ExcessMoney> getExcessMoney(Long profileId, SiteCurrency depositCurrency) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return excessMoneyConfigs.stream()
                .filter(isApplicableForProfile(profile))
                .findFirst()
                .flatMap(
                    config ->
                        getExcessMoney(config, profileId, depositCurrency)
                            .map(excess -> new ExcessMoney(config, excess))
                );
        } catch (Exception ex) {
            // todo: Should likely move this to reliable kafka to tw-task consumer & not swallow this error here
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return Optional.empty();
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

    private Optional<MoneyValue> getExcessMoney(ExcessMoneyRefundRule config, Long profileId, SiteCurrency depositCurrency) {
        var totalCashBalanceValueOptional = getTotalCashBalanceValue(profileId, config.getLimitCurrency());

        if (totalCashBalanceValueOptional.isEmpty()) {
            return Optional.empty();
        }

        MoneyValue totalCashBalanceValue = totalCashBalanceValueOptional.get();
        log.info("[EXCESS MONEY] Total balance for profile={} is={} {}", profileId, totalCashBalanceValue.getValue(), totalCashBalanceValue.getCurrency());

        if (totalCashBalanceValue.getValue().compareTo(config.getLimitAmount()) <= 0) {
            return Optional.empty();
        }

        BigDecimal excessMoney = totalCashBalanceValue.getValue().subtract(config.getTargetBalanceAmountAfterExcessRefund());
        BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(getRate(config.getLimitCurrency(), depositCurrency));

        return Optional.of(new MoneyValue(excessMoneyInDepositCurrency, depositCurrency));
    }

    private Optional<MoneyValue> getTotalCashBalanceValue(Long profileId, SiteCurrency cumulativeCurrency) {
        BalancesQuery query = new BalancesQuery(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS), false);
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
