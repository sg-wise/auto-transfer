package com.transferwise.autotransfer.infrastructure.service

import com.google.common.collect.ImmutableSet
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountOrUseAssetsToRestoreMca
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountToRestoreMca
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountOrUseAssetsToAvoidMcaRestriction
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountToAvoidMcaRestriction
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.ProfileType
import com.wise.balance.interfaces.vo.MoneyValue
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification;
import spock.lang.Unroll

import java.time.ZoneId

class NotificationHandlerServiceTest extends Specification {
    private NotificationHandlerService notificationHandlerService = new NotificationHandlerService()

    @Unroll
    def "McaRestricted notification commands are built as expected"() {
        given:
            def profile = new PersonalProfile(
                id: 1L,
                userId: 2L,
                address: new Address("", "", profileCountry.countryISO2code(), "", "", ""),
                type: ProfileType.PERSONAL
            )
            def moneyValueInDepositCurrency = new MoneyValue(BigDecimal.valueOf(7.00), SiteCurrency.USD)
            def moneyValueInLimitCurrency = new MoneyValue(BigDecimal.valueOf(9.99), SiteCurrency.SGD)
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(profileCountry)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.SGD)
                .limitAmount(BigDecimal.valueOf(5000))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .mcaRestrictedNotificationTemplate(mcaRestrictedNotification)
                .build()
        and:
            def excessMoney = new ExcessMoney(rule, moneyValueInDepositCurrency, moneyValueInLimitCurrency, profile)
        when:
            def command = notificationHandlerService.buildNotificationCommandForMcaRestricted(excessMoney)
        then:
            command.notificationId == expectedNotificationId
            command.payload == expectedPayload
        where:
            profileCountry | mcaRestrictedNotification                       || expectedNotificationId                   | expectedPayload
            Country.SG     | new SetExternalAccountOrUseAssetsToRestoreMca() || "sg-hold-excess-money-restriction-alert" | [withdrawAmount: "9.99", limitAmount:"5,000", holdState: "POST"]
            Country.SG     | new SetExternalAccountToRestoreMca()            || "balance-limit-account-restricted"       | [locale: "SG"]
            Country.MY     | new SetExternalAccountToRestoreMca()            || "balance-limit-account-restricted"       | [locale: "MY"]
            Country.JP     | new SetExternalAccountToRestoreMca()            || "balance-limit-account-restricted"       | [locale: "JP"]
    }

    @Unroll
    def "HoldLimitBreached notification commands are built as expected"() {
        given:
            def profile = new PersonalProfile(
                id: 1L,
                userId: 2L,
                address: new Address("", "", profileCountry.countryISO2code(), "", "", ""),
                type: ProfileType.PERSONAL
            )
            def moneyValueInDepositCurrency = new MoneyValue(BigDecimal.valueOf(9.99), limitCurrency)
            def moneyValueInLimitCurrency = new MoneyValue(BigDecimal.valueOf(9.99), limitCurrency)
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(profileCountry)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(limitCurrency)
                .limitAmount(BigDecimal.valueOf(5000))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .holdLimitBreachedNotificationTemplate(holdLimitBreachedNotification)
                .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
                .build()
        and:
            def excessMoney = new ExcessMoney(rule, moneyValueInDepositCurrency, moneyValueInLimitCurrency, profile)
        when:
            def command = notificationHandlerService.buildNotificationCommandForHoldLimitBreached(excessMoney)
        then:
            command.notificationId == expectedNotificationId
            command.payload == expectedPayload
        where:
            profileCountry | limitCurrency    | holdLimitBreachedNotification                            || expectedNotificationId                   | expectedPayload
            Country.SG     | SiteCurrency.SGD | new SetExternalAccountOrUseAssetsToAvoidMcaRestriction() || "sg-hold-excess-money-restriction-alert" | [withdrawAmount: "9.99", limitAmount:"5,000", holdState: "PRE"]
            Country.SG     | SiteCurrency.SGD | new SetExternalAccountToAvoidMcaRestriction()            || "balance-limit-exceed-reminder"          | [locale: "SG", excessAmount: [currency: "SGD", amount: 9.99]]
            Country.MY     | SiteCurrency.MYR | new SetExternalAccountToAvoidMcaRestriction()            || "balance-limit-exceed-reminder"          | [locale: "MY", excessAmount: [currency: "MYR", amount: 9.99]]
            Country.JP     | SiteCurrency.JPY | new SetExternalAccountToAvoidMcaRestriction()            || "balance-limit-exceed-reminder"          | [locale: "JP", excessAmount: [currency: "JPY", amount: 9.99]]
    }
}
