package com.transferwise.autotransfer.infrastructure.service.limits;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;

import java.math.BigDecimal;

public class DefaultLimitProvider implements LimitProvider {
    private final SiteCurrency limitCurrency;
    private final BigDecimal limitAmount;
    private final BigDecimal targetBalanceAmountAfterExcessRefund;

    public DefaultLimitProvider(BigDecimal limitAmount, SiteCurrency limitCurrency) {
        this.limitAmount = limitAmount;
        this.limitCurrency = limitCurrency;
        this.targetBalanceAmountAfterExcessRefund = limitAmount;
    }

    public DefaultLimitProvider(BigDecimal limitAmount, SiteCurrency limitCurrency, BigDecimal targetBalanceAmountAfterExcessRefund) {
        this.limitAmount = limitAmount;
        this.limitCurrency = limitCurrency;
        this.targetBalanceAmountAfterExcessRefund = targetBalanceAmountAfterExcessRefund;
    }

    @Override
    public SiteCurrency getLimitCurrency() {
        return limitCurrency;
    }

    @Override
    public BigDecimal getLimitAmount(Profile profile) {
        return limitAmount;
    }

    @Override
    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        return targetBalanceAmountAfterExcessRefund;
    }
}
