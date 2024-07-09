package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.config.BalancesExcessMoneyConfiguration
import com.transferwise.autotransfer.config.SingaporeDynamicLimitAmountProvider
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.mock
import static org.mockito.Mockito.when

class ExcessMoneyMockRules {
    def static getDefaultTestRuleForSingapore() {
        def singaporeDynamicLimit = mock(SingaporeDynamicLimitAmountProvider)
        when(singaporeDynamicLimit.getLimitAmount(any(Profile))).thenReturn(BigDecimal.valueOf(5000L))
        when(singaporeDynamicLimit.getTargetBalanceAmountAfterExcessRefund(any(Profile))).thenReturn(BigDecimal.valueOf(5000L))
        return BalancesExcessMoneyConfiguration.getSingaporeExcessMoneyRefundRule(singaporeDynamicLimit)
    }

    def static getDefaultTestRuleForMalaysia() {
        BalancesExcessMoneyConfiguration.getMalaysiaExcessMoneyRefundRule()
    }

    def static getDefaultTestRuleForJapan() {
        BalancesExcessMoneyConfiguration.getJapanExcessMoneyRefundRule()
    }

    def static getDefaultTestRuleGivenCurrency(SiteCurrency siteCurrency) {
        switch (siteCurrency) {
            case SiteCurrency.MYR -> getDefaultTestRuleForMalaysia()
            case SiteCurrency.SGD -> getDefaultTestRuleForSingapore()
            case SiteCurrency.JPY -> getDefaultTestRuleForJapan()
        }
    }
}
