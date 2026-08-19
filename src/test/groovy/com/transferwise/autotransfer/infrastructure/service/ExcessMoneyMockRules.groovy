package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.config.BalancesExcessMoneyConfiguration
import com.transferwise.autotransfer.infrastructure.service.limits.JapanLimitProvider
import com.transferwise.autotransfer.infrastructure.service.limits.MalaysiaLimitProvider
import com.transferwise.autotransfer.infrastructure.service.limits.SingaporeLimitProvider
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.mock
import static org.mockito.Mockito.when

class ExcessMoneyMockRules {
    def static getDefaultTestRuleForSingapore() {
        def singaporeLimitProvider = mock(SingaporeLimitProvider)
        when(singaporeLimitProvider.getLimitAmount(any(Profile))).thenReturn(BigDecimal.valueOf(5000L))
        when(singaporeLimitProvider.getRemediationTriggerAmount(any(Profile))).thenReturn(BigDecimal.valueOf(5000L))
        when(singaporeLimitProvider.getLimitCurrency()).thenReturn(SiteCurrency.SGD)
        when(singaporeLimitProvider.getTargetBalanceAmountAfterExcessRefund(any(Profile))).thenReturn(BigDecimal.valueOf(5000L))
        return getDefaultTestRuleForSingapore(singaporeLimitProvider)
    }

    def static getDefaultTestRuleForSingapore(SingaporeLimitProvider singaporeLimitProvider) {
        return BalancesExcessMoneyConfiguration.getSingaporeExcessMoneyRefundRule(singaporeLimitProvider)
    }

    def static getDefaultTestRuleForMalaysia() {
        def malaysiaLimitProvider = mock(MalaysiaLimitProvider)
        when(malaysiaLimitProvider.getLimitAmount(any(Profile))).thenReturn(BigDecimal.valueOf(20_000L))
        when(malaysiaLimitProvider.getRemediationTriggerAmount(any(Profile))).thenReturn(BigDecimal.valueOf(20_001L))
        when(malaysiaLimitProvider.getTargetBalanceAmountAfterExcessRefund(any(Profile))).thenReturn(BigDecimal.valueOf(19_900L))
        when(malaysiaLimitProvider.getLimitCurrency()).thenReturn(SiteCurrency.MYR)
        BalancesExcessMoneyConfiguration.getMalaysiaExcessMoneyRefundRule(malaysiaLimitProvider)
    }

    def static getDefaultTestRuleForJapan() {
        def japanLimitProvider = mock(JapanLimitProvider)
        when(japanLimitProvider.getLimitAmount(any(Profile))).thenReturn(BigDecimal.valueOf(1_000_000L))
        when(japanLimitProvider.getTargetBalanceAmountAfterExcessRefund(any(Profile))).thenReturn(BigDecimal.valueOf(990_000L))
        when(japanLimitProvider.getLimitCurrency()).thenReturn(SiteCurrency.JPY)
        BalancesExcessMoneyConfiguration.getJapanExcessMoneyRefundRule(japanLimitProvider)
    }

    def static getDefaultTestRuleGivenCurrency(SiteCurrency siteCurrency) {
        switch (siteCurrency) {
            case SiteCurrency.MYR -> getDefaultTestRuleForMalaysia()
            case SiteCurrency.SGD -> getDefaultTestRuleForSingapore()
            case SiteCurrency.JPY -> getDefaultTestRuleForJapan()
        }
    }
}
