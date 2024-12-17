package com.transferwise.autotransfer.config;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.model.DepositLimit;
import com.transferwise.autotransfer.model.MoneyHeldLimit;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
@Slf4j
public class GetMoneyHeld {

    private final ExcessMoneyConditionService excessMoneyConditionService;
    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final Collection<ExcessMoneyRefundRule> excessMoneyConfigs;

    public Optional<MoneyHeldLimit> getMoneyHeld(Long profileId, boolean includeMoneyHeld) {
        // Get hold limit
        Optional<MoneyValue> maybeHoldLimit = getHoldLimit(profileId);
        if (maybeHoldLimit.isEmpty()) {
            return Optional.empty();
        }
        MoneyValue holdLimit = maybeHoldLimit.get();
        if (!includeMoneyHeld) {
            return Optional.of(new MoneyHeldLimit(Optional.empty(), holdLimit));
        }
        Optional<MoneyValue> maybeTotalCashBalanceInLimitCurrency = getMoneyHeldByProfile(profileId, holdLimit.getCurrency());
        MoneyValue moneyHeld = maybeTotalCashBalanceInLimitCurrency.orElseGet(
            () -> new MoneyValue(BigDecimal.ZERO, holdLimit.getCurrency()));
        return Optional.of(new MoneyHeldLimit(Optional.of(moneyHeld), holdLimit));
    }

    public Optional<DepositLimit> getRemainingMoney(Long profileId, SiteCurrency currency) {
        Optional<MoneyValue> maybeHoldLimit = getHoldLimit(profileId);
        if (maybeHoldLimit.isEmpty()) {
            return Optional.empty();
        }
        MoneyValue holdLimit = maybeHoldLimit.get();

        SiteCurrency ccy = currency == null ? holdLimit.getCurrency() : currency;

        Optional<MoneyValue> maybeTotalCashBalance = getMoneyHeldByProfile(profileId, ccy);

        MoneyValue moneyHeld = maybeTotalCashBalance.orElseGet(
            () -> new MoneyValue(BigDecimal.ZERO, holdLimit.getCurrency()));
        return Optional.of(new DepositLimit(getRemainingContributionAmountInTotalCashBalanceCcy(moneyHeld, holdLimit), holdLimit));
    }

    private MoneyValue getRemainingContributionAmountInTotalCashBalanceCcy(MoneyValue totalCashBalance, MoneyValue holdLimit) {
        if (holdLimit.getCurrency().equals(totalCashBalance.getCurrency())) {
            BigDecimal remainingAmount = holdLimit.getValue().subtract(totalCashBalance.getValue()).max(BigDecimal.ZERO);
            return new MoneyValue(remainingAmount, totalCashBalance.getCurrency());
        }

        BigDecimal totalCashBalanceInLimitCcy = totalCashBalance.getValue().multiply(excessMoneyConditionService.getRate(totalCashBalance.getCurrency(), holdLimit.getCurrency()));

        return
            new MoneyValue(holdLimit.getValue()
                .subtract(totalCashBalanceInLimitCcy.max(BigDecimal.ZERO))
                .multiply(excessMoneyConditionService.getRate(holdLimit.getCurrency(), totalCashBalance.getCurrency()))
                    ,totalCashBalance.getCurrency());
    }

    private Optional<MoneyValue> getMoneyHeldByProfile(Long profileId, SiteCurrency currency) {
        return excessMoneyConditionService.getTotalAvailableFundsInCurrency(profileId, currency);
    }

    private Optional<MoneyValue> getHoldLimit(Long profileId) {
        Profile profile = profileClient.getProfileById(profileId);
        Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
        Optional<ExcessMoneyRefundRule> maybeExcessMoneyRefundRule = applicableExcessRefundRule(profile);
        if (maybeExcessMoneyRefundRule.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal limitAmount = maybeExcessMoneyRefundRule.get().getLimitAmount(profile);
        SiteCurrency limitCurrency = maybeExcessMoneyRefundRule.get().getLimitCurrency();
        return Optional.of(new MoneyValue(limitAmount, limitCurrency));
    }

    private Optional<ExcessMoneyRefundRule> applicableExcessRefundRule(Profile profile) {
        try {
            return excessMoneyConfigs.stream()
                .filter(excessMoneyConditionService.isApplicableForProfile(profile))
                .findFirst();
        } catch (Exception ex) {
            log.error("Failed to compute ExcessMoneyRefundRule for profile id={} [{}]", profile.getId(), ex.getMessage(), ex);
            return Optional.empty();
        }
    }
}
