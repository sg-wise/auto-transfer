package com.transferwise.autotransfer.config;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.common.RateService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.DepositLimit;
import com.transferwise.autotransfer.model.MoneyHeldLimit;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.query.GetAvailableFundsQuery;
import com.wise.balance.interfaces.response.AvailableFundsResponse;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.OwnershipValue;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Component
@AllArgsConstructor
@Slf4j
public class GetMoneyHeld {

    private static final String EXCLUDE_SG_DIVESTED_PROFILES = "exclude-sg-divested-profiles";

    @Qualifier("cached")
    private final ProfileClient profileClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final GetExcessMoneyRefundRule getExcessMoneyRefundRule;
    private final RateService rateService;
    private final Features features;

    public Optional<MoneyHeldLimit> getMoneyHeld(Long profileId, boolean includeMoneyHeld) {
        Profile profile = profileClient.getProfileById(profileId);
        Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
        return getMoneyHeld(profile, includeMoneyHeld);
    }

    public Optional<MoneyHeldLimit> getMoneyHeld(Profile profile, boolean includeMoneyHeld) {
        Optional<ExcessMoneyRefundRule> maybeExcessMoneyRefundRule = getExcessMoneyRefundRule.getApplicableRule(profile);

        if (maybeExcessMoneyRefundRule.map(ExcessMoneyRefundRule::getProfileCountry).filter(Country.SG::equals).isPresent()
            && features.isEnabledForProfile(EXCLUDE_SG_DIVESTED_PROFILES, profile.getId())) {

            log.info("Profile {} is excluded from hold limit using feature flag {}", profile.getId(), EXCLUDE_SG_DIVESTED_PROFILES);
            return Optional.empty();
        }

        Optional<MoneyValue> maybeHoldLimit = getHoldLimit(profile, maybeExcessMoneyRefundRule);
        if (maybeHoldLimit.isEmpty()) {
            return Optional.empty();
        }

        MoneyValue holdLimit = maybeHoldLimit.get();
        MoneyHeldLimit.MoneyHeldLimitBuilder moneyHeldLimitBuilder = MoneyHeldLimit.builder()
            .limitAmount(holdLimit);
        if (includeMoneyHeld) {
            Optional<MoneyValue> maybeTotalCashBalanceInLimitCurrency = getMoneyHeldByProfile(profile.getId(), holdLimit.getCurrency());
            moneyHeldLimitBuilder.moneyHeldInCash(maybeTotalCashBalanceInLimitCurrency.or(
                () -> Optional.of(new MoneyValue(BigDecimal.ZERO, holdLimit.getCurrency()))
            ));
        } else {
            moneyHeldLimitBuilder.moneyHeldInCash(Optional.empty());
        }

        return Optional.of(moneyHeldLimitBuilder.build());
    }

    public Optional<DepositLimit> getRemainingMoney(Long profileId, SiteCurrency currency) {
        Profile profile = profileClient.getProfileById(profileId);
        Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
        Optional<MoneyValue> maybeHoldLimit = getHoldLimit(profile);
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

        BigDecimal totalCashBalanceInLimitCcy = totalCashBalance.getValue().multiply(
            rateService.getRate(totalCashBalance.getCurrency(), holdLimit.getCurrency())
        );

        return
            new MoneyValue(holdLimit.getValue()
                .subtract(totalCashBalanceInLimitCcy.max(BigDecimal.ZERO))
                .multiply(rateService.getRate(holdLimit.getCurrency(), totalCashBalance.getCurrency()))
                , totalCashBalance.getCurrency());
    }

    private Optional<MoneyValue> getMoneyHeldByProfile(Long profileId, SiteCurrency currency) {
        GetAvailableFundsQuery query = GetAvailableFundsQuery.builder()
            .currency(currency)
            .allowOtherCurrencies(true)
            .ignoreConversionFees(true)
            .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
            .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .ownerships(List.of(OwnershipValue.OWNER))
            .build();

        AvailableFundsResponse availableFunds = balanceClient.getAvailableFunds(profileId, query);

        return availableFunds == null ? Optional.empty() : Optional.of(availableFunds.getAmount());
    }

    private Optional<MoneyValue> getHoldLimit(Profile profile) {
        Optional<ExcessMoneyRefundRule> maybeExcessMoneyRefundRule = getExcessMoneyRefundRule.getApplicableRule(profile);
        return getHoldLimit(profile, maybeExcessMoneyRefundRule);
    }

    private Optional<MoneyValue> getHoldLimit(Profile profile, Optional<ExcessMoneyRefundRule> maybeExcessMoneyRefundRule) {
        if (maybeExcessMoneyRefundRule.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal limitAmount = maybeExcessMoneyRefundRule.get().getLimitAmount(profile);
        SiteCurrency limitCurrency = maybeExcessMoneyRefundRule.get().getLimitCurrency();
        return Optional.of(new MoneyValue(limitAmount, limitCurrency));
    }
}
