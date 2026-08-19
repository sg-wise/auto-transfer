package com.transferwise.autotransfer.model

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountToRestoreMca
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.factory.TestLimitProvider
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll

import java.time.ZoneId

class ExcessMoneySpec extends Specification {

    private Profile profile = ProfileFactory.aProfileWithProperties(id: 1L, country: Country.MY)

    @Unroll
    def "exceedsRemediationThreshold returns #expected when actual balance is #actualBalance"() {
        given:
            def limitProvider = new TestLimitProvider(
                limitAmount: BigDecimal.valueOf(20_000),
                remediationTriggerAmount: BigDecimal.valueOf(20_001),
                targetBalance: BigDecimal.valueOf(19_900),
                currency: SiteCurrency.MYR
            )
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(Country.MY)
                .profileTypes(Set.of(ProfileType.PERSONAL))
                .limitProvider(limitProvider)
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Kuala_Lumpur")))
                .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
                .build()

            def excessValue = actualBalance.subtract(BigDecimal.valueOf(19_900))
            def excessAmountInLimitCurrency = new MoneyValue(excessValue, SiteCurrency.MYR)
            def excessMoney = new ExcessMoney(rule, excessAmountInLimitCurrency, excessAmountInLimitCurrency, profile)

        expect:
            excessMoney.exceedsRemediationThreshold() == expected

        where:
            actualBalance                 | expected
            BigDecimal.valueOf(20_000.50) | false
            BigDecimal.valueOf(20_000.99) | false
            new BigDecimal("20001")       | true
            BigDecimal.valueOf(20_100)    | true
    }

    def "exceedsRemediationThreshold uses default threshold when not overridden"() {
        given:
            def limitProvider = new TestLimitProvider(
                limitAmount: BigDecimal.valueOf(5_000),
                remediationTriggerAmount: BigDecimal.valueOf(5_000),
                targetBalance: BigDecimal.valueOf(4_950),
                currency: SiteCurrency.SGD
            )
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(Country.SG)
                .profileTypes(Set.of(ProfileType.PERSONAL))
                .limitProvider(limitProvider)
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
                .build()
            def sgProfile = ProfileFactory.aProfileWithProperties(id: 2L, country: Country.SG)
            // Balance of 5000.01: excess = 5000.01 - 4950 = 50.01
            def excessAmountInLimitCurrency = new MoneyValue(new BigDecimal("50.01"), SiteCurrency.SGD)
            def excessMoney = new ExcessMoney(rule, excessAmountInLimitCurrency, excessAmountInLimitCurrency, sgProfile)

        expect:
            excessMoney.exceedsRemediationThreshold() == true
    }

}
