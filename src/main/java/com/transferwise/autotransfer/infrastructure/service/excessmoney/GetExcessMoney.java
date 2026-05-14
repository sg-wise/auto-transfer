package com.transferwise.autotransfer.infrastructure.service.excessmoney;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.common.RateService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@RequiredArgsConstructor
@Service
public class GetExcessMoney {

    private final ProfileService profileService;
    private final BalanceService balanceService;
    private final RateService rateService;
    private final GetExcessMoneyRefundRule getExcessMoneyRefundRule;

    public static final Set<String> CUMULATIVE_AGGREGATION_PARTNERS = Set.of("tigerbrokers-cards");

    public boolean exists(Long profileId) {
        return execute(profileId).isPresent();
    }

    public Optional<ExcessMoney> execute(Long profileId) {
        try {
            Profile profile = profileService.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return getExcessMoneyRefundRule.getApplicableRule(profile)
                .flatMap(config -> getExcessMoneyInLimitCurrency(config, profile));
        } catch (Exception ex) {
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    public Optional<ExcessMoney> execute(Long profileId, SiteCurrency currency) {
        try {
            Profile profile = profileService.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return getExcessMoneyRefundRule.getApplicableRule(profile)
                .flatMap(config -> getExcessMoneyInCurrency(config, profile, currency));
        } catch (Exception ex) {
            // todo: Should likely move this to reliable kafka to tw-task consumer & not swallow this error here
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    public boolean willAmountBreachLimit(Long profileId, List<MoneyValue> amounts) {
        try {
            Profile profile = profileService.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return getExcessMoneyRefundRule.getApplicableRule(profile)
                .map(config -> isAmountBreachingLimit(config, profile, amounts))
                .orElse(true);
        } catch(Exception ex) {
            log.error("Failed to compute willAmountBreachLimit for profile id={}", profileId, ex);
            return true;
        }
    }

    private boolean isAmountBreachingLimit(ExcessMoneyRefundRule config, Profile profile, List<MoneyValue> newAmounts) {
        var balances = balanceService.getAllBalances(profile.getId());

        // Exclude currencies with STANDARD+INVESTED balances from excess money checks
        // Only STANDARD balance type matters - SAVINGS investments should not bypass limit checks
        var investedBalanceCurrencies = balances.stream()
            .filter(balance -> BalanceTypeValue.STANDARD.name().equals(balance.getType()))
            .filter(balance -> !InvestmentStateValue.NOT_INVESTED.name().equals(balance.getInvestmentState()))
            .map(BalanceValue::getCurrency)
            .toList();

        var uninvestedNewAmounts = newAmounts.stream()
            .filter(newAmount -> !investedBalanceCurrencies.contains(newAmount.getCurrency()))
            .toList();

        Optional<MoneyValue> totalCashBalanceValueOptional = balanceService.getTotalCashBalanceValue(config.getLimitCurrency(), balances);
        if (totalCashBalanceValueOptional.isEmpty()) {
            return false;
        }

        BigDecimal totalCashBalanceValue = totalCashBalanceValueOptional.get().getValue();

        BigDecimal totalNewAmountsInLimitCurrency = uninvestedNewAmounts.stream()
            .map(amount -> amount.getValue().multiply(rateService.getRate(amount.getCurrency(), config.getLimitCurrency())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal newTotalBalance = totalCashBalanceValue.add(totalNewAmountsInLimitCurrency);

        log.info("[EXCESS MONEY] Total balance for profile={} after adding {} amounts will be={} {}",
            profile.getId(), uninvestedNewAmounts.size(), newTotalBalance, config.getLimitCurrency());

        return newTotalBalance.compareTo(config.getLimitAmount(profile)) > 0;
    }

    private Optional<ExcessMoney> getExcessMoneyInCurrency(ExcessMoneyRefundRule config, Profile profile, SiteCurrency currency) {
        Optional<ExcessMoney> excessMoneyInLimitCurrencyOptional = getExcessMoneyInLimitCurrency(config, profile);
        if (excessMoneyInLimitCurrencyOptional.isEmpty()) {
            return Optional.empty();
        }

        BigDecimal excessMoney = excessMoneyInLimitCurrencyOptional.get().getExcessAmount().getValue();
        BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(rateService.getRate(config.getLimitCurrency(), currency))
            .setScale(2, RoundingMode.HALF_UP);

        return Optional.of(new ExcessMoney(config, new MoneyValue(excessMoneyInDepositCurrency, currency),
            excessMoneyInLimitCurrencyOptional.get().getExcessAmountInLimitCurrency(), profile));
    }

    private Optional<ExcessMoney> getExcessMoneyInLimitCurrency(ExcessMoneyRefundRule config, Profile profile) {
        var totalCashBalanceValueOptional = config.getLimitProvider().shouldAggregateRelatedProfiles(profile)
                ? getBalanceValueForAllDuplicateProfilesOptional(config, profile) : balanceService.getTotalCashBalanceValue(profile.getId(), config.getLimitCurrency());

        if (totalCashBalanceValueOptional.isEmpty()) {
            return Optional.empty();
        }

        MoneyValue totalCashBalanceValue = totalCashBalanceValueOptional.get();
        log.info("[EXCESS MONEY] Total balance for profile={} is={} {}", profile.getId(), totalCashBalanceValue.getValue(), totalCashBalanceValue.getCurrency());

        if (totalCashBalanceValue.getValue().compareTo(config.getLimitAmount(profile)) <= 0) {
            return Optional.empty();
        }

        BigDecimal excessMoney = totalCashBalanceValue.getValue().subtract(config.getTargetBalanceAmountAfterExcessRefund(profile))
            .setScale(2, RoundingMode.HALF_UP);
        return Optional.of(new ExcessMoney(config, new MoneyValue(excessMoney, config.getLimitCurrency()), new MoneyValue(excessMoney, config.getLimitCurrency()), profile));
    }

    private Optional<MoneyValue> getBalanceValueForAllDuplicateProfilesOptional(ExcessMoneyRefundRule config, Profile profile) {
        log.info("Getting balance for all duplicate profiles for profile={}", profile.getId());

        List<Profile> allProfiles = new ArrayList<>(profileService.getDuplicatesForProfile(profile.getId())
                .stream()
                .filter(duplicateProfile -> {
                    Optional<ExcessMoneyRefundRule> duplicateRule = getExcessMoneyRefundRule.getApplicableRule(duplicateProfile);
                    return duplicateRule.isPresent() && duplicateRule.get().equals(config);
                })
                .toList());
        allProfiles.add(profile);

        log.info("All profiles to aggregate for profile={}: {}", profile.getId(),
            allProfiles.stream()
                .map(Profile::getId)
                .map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(", ")));

        BigDecimal totalBalance = allProfiles.stream()
                .map(p -> {
                    Optional<MoneyValue> balanceOpt = balanceService.getTotalCashBalanceValue(p.getId(), config.getLimitCurrency());
                    BigDecimal balance = balanceOpt.map(MoneyValue::getValue).orElse(BigDecimal.ZERO);
                    log.info("Balance for profile={} is {} {}", p.getId(), balance, config.getLimitCurrency());
                    return balanceOpt;
                })
                .filter(Optional::isPresent)
                .map(Optional::get)
                .map(MoneyValue::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        log.info("Total aggregated balance for profile={} is {} {}", profile.getId(), totalBalance, config.getLimitCurrency());

        return totalBalance.compareTo(BigDecimal.ZERO) == 0
                ? Optional.empty()
                : Optional.of(new MoneyValue(totalBalance, config.getLimitCurrency()));
    }

}
