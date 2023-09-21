package com.transferwise.autotransfer.config

import com.google.common.collect.ImmutableSet
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.ProfileType
import spock.lang.Specification

import java.time.ZoneId

class ExcessMoneyRefundRuleTest extends Specification {

    def "throws IllegalArgumentException if limit and targetAmount are incorrectly configured"() {
        when:
            ExcessMoneyRefundRule.builder()
                    .profileCountry(Country.SG)
                    .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                    .limitCurrency(SiteCurrency.SGD)
                    .limitAmount(BigDecimal.valueOf(4000))
                    .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
                    .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                    .missingExcessRecipientNotificationId("sgd-notification-id")
                    .build()
        then:
            thrown(IllegalArgumentException)
    }

    def "throws IllegalArgumentException if deactivation config and refund freq incorrectly configured"() {
        when:
            ExcessMoneyRefundRule.builder()
                    .profileCountry(Country.SG)
                    .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                    .limitCurrency(SiteCurrency.SGD)
                    .limitAmount(BigDecimal.valueOf(4000))
                    .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
                    .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                    .deactivationConfig(DeactivationConfig.END_OF_BUFFER_PERIOD)
                    .missingExcessRecipientNotificationId("sgd-notification-id")
                    .build()
        then:
            thrown(IllegalArgumentException)
    }

    def "builds rule with with correct values"() {
        when:
            def rule = ExcessMoneyRefundRule.builder()
                    .profileCountry(Country.SG)
                    .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                    .limitCurrency(SiteCurrency.SGD)
                    .limitAmount(BigDecimal.valueOf(5020))
                    .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
                    .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                    .deactivationConfig(DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION)
                    .missingExcessRecipientNotificationId("sgd-notification-id")
                    .mcaDeactivatedNotificationId("a-notification-id")
                    .build()
        then:
            notThrown(IllegalArgumentException)
        and:
            rule.limitCurrency == SiteCurrency.SGD
            rule.limitAmount == BigDecimal.valueOf(5020)
            rule.targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(5000)
    }
}
