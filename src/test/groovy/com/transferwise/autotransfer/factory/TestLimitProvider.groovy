package com.transferwise.autotransfer.factory

import com.transferwise.autotransfer.infrastructure.service.limits.LimitProvider
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile

import java.math.BigDecimal

class TestLimitProvider implements LimitProvider {
    BigDecimal limitAmount
    BigDecimal remediationTriggerAmount
    BigDecimal targetBalance
    SiteCurrency currency

    TestLimitProvider() {}

    TestLimitProvider(BigDecimal limitAmount, SiteCurrency currency, BigDecimal targetBalance, BigDecimal remediationTriggerAmount) {
        this.limitAmount = limitAmount
        this.currency = currency
        this.targetBalance = targetBalance
        this.remediationTriggerAmount = remediationTriggerAmount
    }

    @Override
    SiteCurrency getLimitCurrency() { return currency }

    @Override
    BigDecimal getLimitAmount(Profile profile) { return limitAmount }

    @Override
    BigDecimal getRemediationTriggerAmount(Profile profile) { return remediationTriggerAmount }

    @Override
    BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) { return targetBalance }
}
