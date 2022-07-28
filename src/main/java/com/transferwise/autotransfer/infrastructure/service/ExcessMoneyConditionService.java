package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.balance.api.vo.v2.BalanceValue;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import ee.tw.rate.core.SimpleRateClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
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

    public boolean isApplicable(Profile profile) {
        return excessMoneyConfigs.stream()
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
        Optional<MoneyValue> primaryVisibleBalancesOptional = getPrimaryVisibleBalances(profileId, config.getLimitCurrency());
        Optional<MoneyValue> allBalancesOptional = getAllBalances(profileId, config.getLimitCurrency());

        Optional<MoneyValue> totalBalanceOptional;
        if (isFeatureEnabledForProfile(INCLUDE_JARS_IN_LIMIT, profileId)) {
            totalBalanceOptional = allBalancesOptional;
        } else {
            totalBalanceOptional = primaryVisibleBalancesOptional;
        }

        if (totalBalanceOptional.isEmpty()) {
            log.warn("[EXCESS MONEY] Missing borderless account for profile={}", profileId);
            return Optional.empty();
        }

        MoneyValue totalBalance = totalBalanceOptional.get();
        log.info("[EXCESS MONEY] Total balance for profile={} is={}{}", profileId, totalBalance.getValue(), totalBalance.getCurrency());

        if (totalBalance.getValue().compareTo(config.getLimitAmount()) <= 0) {
            return Optional.empty();
        }

        BigDecimal excessMoney = totalBalance.getValue().subtract(config.getTargetBalanceAmountAfterExcessRefund());
        BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(getRate(config.getLimitCurrency(), depositCurrency));

        return Optional.of(new MoneyValue(excessMoneyInDepositCurrency, depositCurrency));
    }

    public Optional<MoneyValue> getPrimaryVisibleBalances(Long profileId, SiteCurrency cumulativeCurrency) {
        Optional<AccountResponse> accountResponse = balanceClient.getActiveAccount(profileId);
        if (accountResponse.isEmpty()) {
            return Optional.empty();
        }
        List<MoneyValue> balanceList = accountResponse.get().getBalances().stream()
                .map(BalanceValue::getAmount)
                .collect(Collectors.toList());
        BigDecimal totalBalance = BigDecimal.ZERO;
        for (MoneyValue balance : balanceList) {
            totalBalance = totalBalance.add(balance.getValue().multiply(getRate(balance.getCurrency(), cumulativeCurrency)));
        }
        return Optional.of(new MoneyValue(totalBalance, cumulativeCurrency));
    }

    private Optional<MoneyValue> getAllBalances(Long profileId, SiteCurrency cumulativeCurrency) {
        List<BalanceTypeValue> values = List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS);
        BalancesQuery query = new BalancesQuery(values, false);
        return getQueriedBalances(profileId, cumulativeCurrency, query);
    }

    private Optional<MoneyValue> getQueriedBalances(Long profileId, SiteCurrency cumulativeCurrency, BalancesQuery query) {
        List<com.wise.balance.interfaces.vo.v4.BalanceValue> balanceResponse = balanceClient.getProfileBalances(profileId, query);

        if (balanceResponse.isEmpty()) {
            return Optional.empty();
        }

        Map<Boolean, List<com.wise.balance.interfaces.vo.v4.BalanceValue>> partitionedByPrimary =
                balanceResponse.stream()
                .collect(Collectors.partitioningBy(com.wise.balance.interfaces.vo.v4.BalanceValue::isPrimary));

        List<com.wise.balance.interfaces.vo.MoneyValue> primaryBalanceList =
                partitionedByPrimary.get(true).stream()
                .map(com.wise.balance.interfaces.vo.v4.BalanceValue::getAmount)
                .collect(Collectors.toList());

        Optional<MoneyValue> primaryBalanceValue = calculateBalance(primaryBalanceList, cumulativeCurrency);

        if (primaryBalanceValue.isEmpty()) {
            log.info("[EXCESS MONEY - Primary] Missing for profile={}", profileId);
        } else {
            log.info("[EXCESS MONEY - Primary] Balance for profile={} is={}{}", profileId, primaryBalanceValue.get().getValue(), primaryBalanceValue.get().getCurrency());
        }
        List<com.wise.balance.interfaces.vo.MoneyValue> nonPrimaryBalanceList =
                partitionedByPrimary.get(false).stream()
                        .map(com.wise.balance.interfaces.vo.v4.BalanceValue::getAmount)
                        .collect(Collectors.toList());

        Optional<MoneyValue> nonPrimaryBalanceValue = calculateBalance(nonPrimaryBalanceList, cumulativeCurrency);

        if (nonPrimaryBalanceValue.isEmpty()) {
            log.info("[EXCESS MONEY - NonPrimary] Missing for profile={}", profileId);
        } else {
            log.info("[EXCESS MONEY - NonPrimary] Balance for profile={} is={}{}", profileId, nonPrimaryBalanceValue.get().getValue(), nonPrimaryBalanceValue.get().getCurrency());
        }
        List<com.wise.balance.interfaces.vo.MoneyValue> balanceList = balanceResponse.stream()
                .map(com.wise.balance.interfaces.vo.v4.BalanceValue::getAmount)
                .collect(Collectors.toList());

        return calculateBalance(balanceList, cumulativeCurrency);
    }

    private Optional<MoneyValue> calculateBalance(List<com.wise.balance.interfaces.vo.MoneyValue> balanceList, SiteCurrency cumulativeCurrency) {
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
