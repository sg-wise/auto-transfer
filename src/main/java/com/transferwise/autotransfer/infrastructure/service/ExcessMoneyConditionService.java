package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.balance.api.vo.v2.BalanceValue;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import ee.tw.rate.api.SimpleRateClient;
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

    public boolean isExcessMoneyRefundRulesApplicableForProfile(Profile profile) {
        return excessMoneyConfigs.stream()
            .anyMatch(isApplicableForProfile(profile));
    }

    public Optional<ExcessMoney> getTriggeredExcessMoneyRefundRule(Long profileId, SiteCurrency depositCurrency) {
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
            log.error("Failed to compute excess money for profile id={} [{}]" + profileId, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    public Optional<MoneyValue> getExcessMoney(Long profileId, SiteCurrency depositCurrency) {
        return getTriggeredExcessMoneyRefundRule(profileId, depositCurrency)
            .map(ExcessMoney::getExcessAmount);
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
        Optional<AccountResponse> accountResponse = balanceClient.getActiveAccount(profileId);
        if (!accountResponse.isPresent()) {
            log.warn("[EXCESS MONEY] Missing borderless account for profile={}", profileId);
            return Optional.empty();
        }

        List<MoneyValue> balanceList = accountResponse.get().getBalances().stream()
            .map(BalanceValue::getAmount)
            .collect(Collectors.toList());

        MoneyValue totalBalance = getTotalBalance(balanceList, config.getLimitCurrency());
        log.info("[EXCESS MONEY] Total balance for profile={} is={}{}", profileId, totalBalance.getValue(), totalBalance.getCurrency());

        if (totalBalance.getValue().compareTo(config.getLimitAmount()) <= 0) {
            return Optional.empty();
        }

        BigDecimal excessMoney = totalBalance.getValue().subtract(config.getTargetBalanceAmountAfterExcessRefund());
        BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(getRate(config.getLimitCurrency(), depositCurrency));

        return Optional.of(new MoneyValue(excessMoneyInDepositCurrency, depositCurrency));
    }

    private MoneyValue getTotalBalance(List<MoneyValue> balanceList, SiteCurrency cumulativeCurrency) {
        BigDecimal totalBalance = BigDecimal.ZERO;
        for (MoneyValue balance : balanceList) {
            totalBalance = totalBalance.add(balance.getValue().multiply(getRate(balance.getCurrency(), cumulativeCurrency)));
        }
        return new MoneyValue(totalBalance, cumulativeCurrency);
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
