package com.transferwise.autotransfer.infrastructure.service

import com.google.common.collect.ImmutableSet
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.config.notification.holdlimitexceeded.HoldLimitExceededBalanceReservationNotificationTemplate
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountOrUseAssetsToRestoreMca
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountToRestoreMca
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountOrUseAssetsToAvoidMcaRestriction
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountToAvoidMcaRestriction
import com.transferwise.autotransfer.infrastructure.service.limits.DefaultLimitProvider
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.notification.AmountInformationPayload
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
    def "SetExternalAccountOrUseAssetsToRestoreMca notification commands are built as expected"() {
        given:
            def profile = new PersonalProfile(
                id: 1L,
                userId: 2L,
                address: new Address(1L, "", "", profileCountry.countryISO2code(), "", "", ""),
                type: ProfileType.PERSONAL
            )
            def moneyValueInDepositCurrency = new MoneyValue(BigDecimal.valueOf(7.00), SiteCurrency.USD)
            def moneyValueInLimitCurrency = new MoneyValue(BigDecimal.valueOf(9.99), SiteCurrency.SGD)
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(profileCountry)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitProvider(new DefaultLimitProvider(new BigDecimal(5000), SiteCurrency.SGD))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .mcaRestrictedNotificationTemplate(new SetExternalAccountOrUseAssetsToRestoreMca())
                .build()
        and:
            def excessMoney = new ExcessMoney(rule, moneyValueInDepositCurrency, moneyValueInLimitCurrency, profile)
        when:
            def command = notificationHandlerService.buildNotificationCommandForMcaRestricted(excessMoney, hasExternalAccount)
        then:
            command.notificationId == "sg-hold-excess-money-restriction-alert"
            command.payload.holdState == "POST"
            command.payload.withdrawAmount == "9.99"
            command.payload.limitAmount == "5,000"
            command.payload.hasExternalAccount == hasExternalAccount
        where:
            profileCountry | hasExternalAccount
            Country.SG     | true
            Country.SG     | false
    }

    @Unroll
    def "SetExternalAccountToRestoreMca notification commands are built as expected"() {
        given:
            def profile = new PersonalProfile(
                id: 1L,
                userId: 2L,
                address: new Address(1L, "", "", profileCountry.countryISO2code(), "", "", ""),
                type: ProfileType.PERSONAL
            )
            def moneyValueInDepositCurrency = new MoneyValue(BigDecimal.valueOf(7.00), SiteCurrency.USD)
            def moneyValueInLimitCurrency = new MoneyValue(BigDecimal.valueOf(9.99), SiteCurrency.SGD)
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(profileCountry)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitProvider(new DefaultLimitProvider(new BigDecimal(5000), SiteCurrency.SGD))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
                .build()
        and:
            def excessMoney = new ExcessMoney(rule, moneyValueInDepositCurrency, moneyValueInLimitCurrency, profile)
        when:
            def command = notificationHandlerService.buildNotificationCommandForMcaRestricted(excessMoney, hasExternalAccount)
        then:
            command.notificationId == "balance-limit-account-restricted"
            command.payload.locale == profileCountry.countryISO2code()
        where:
            profileCountry | hasExternalAccount
            Country.SG     | false
            Country.MY     | false
            Country.JP     | false
    }

    @Unroll
    def "SetExternalAccountOrUseAssetsToAvoidMcaRestriction notification commands are built as expected"() {
        given:
            def profile = new PersonalProfile(
                id: 1L,
                userId: 2L,
                address: new Address(1L, "", "", profileCountry.countryISO2code(), "", "", ""),
                type: ProfileType.PERSONAL
            )
            def moneyValueInDepositCurrency = new MoneyValue(BigDecimal.valueOf(9.99), limitCurrency)
            def moneyValueInLimitCurrency = new MoneyValue(BigDecimal.valueOf(9.99), limitCurrency)
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(profileCountry)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitProvider(new DefaultLimitProvider(new BigDecimal(5000), limitCurrency))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .holdLimitBreachedNotificationTemplate(new SetExternalAccountOrUseAssetsToAvoidMcaRestriction())
                .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
                .build()
        and:
            def excessMoney = new ExcessMoney(rule, moneyValueInDepositCurrency, moneyValueInLimitCurrency, profile)
        when:
            def command = notificationHandlerService.buildNotificationCommandForHoldLimitBreached(excessMoney, hasExternalAccount)
        then:
            command.notificationId == "sg-hold-excess-money-restriction-alert"
            command.payload.holdState == "PRE"
            command.payload.withdrawAmount == "9.99"
            command.payload.limitAmount == "5,000"
            command.payload.hasExternalAccount == hasExternalAccount
        where:
            profileCountry | limitCurrency    | hasExternalAccount
            Country.SG     | SiteCurrency.SGD | true
            Country.SG     | SiteCurrency.SGD | false
    }

    @Unroll
    def "SetExternalAccountToAvoidMcaRestriction notification commands are built as expected"() {
        given:
            def profile = new PersonalProfile(
                id: 1L,
                userId: 2L,
                address: new Address(1L, "", "", profileCountry.countryISO2code(), "", "", ""),
                type: ProfileType.PERSONAL
            )
            def moneyValueInDepositCurrency = new MoneyValue(BigDecimal.valueOf(9.99), limitCurrency)
            def moneyValueInLimitCurrency = new MoneyValue(BigDecimal.valueOf(9.99), limitCurrency)
            def rule = ExcessMoneyRefundRule.builder()
                .profileCountry(profileCountry)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitProvider(new DefaultLimitProvider(new BigDecimal(5000), limitCurrency))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .holdLimitBreachedNotificationTemplate(new SetExternalAccountToAvoidMcaRestriction())
                .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
                .build()
        and:
            def excessMoney = new ExcessMoney(rule, moneyValueInDepositCurrency, moneyValueInLimitCurrency, profile)
        when:
            def command = notificationHandlerService.buildNotificationCommandForHoldLimitBreached(excessMoney, hasExternalAccount)
        then:
            command.notificationId == "balance-limit-exceed-reminder"
            command.payload.locale == profileCountry.countryISO2code()
            command.payload.excessAmount.currency == limitCurrency.alpha3Code
            command.payload.excessAmount.amount == 9.99
        where:
            profileCountry | limitCurrency    | hasExternalAccount
            Country.SG     | SiteCurrency.SGD | false
            Country.MY     | SiteCurrency.MYR | false
            Country.JP     | SiteCurrency.JPY | false
    }

    def "ActionRequiredToReleaseReservation notification commands are built as expected"() {
        given:
            def profileId = 10L
            def userId = 11L
            def launchpadTaskId = 11L
            def transferId = 12L
            def reservationAmount = BigDecimal.TEN
            def reservationCurrency = SiteCurrency.MYR
            def limitAmount = AmountInformationPayload.builder().amount(BigDecimal.valueOf(100)).currency("MYR").build()
            def excessAmount = AmountInformationPayload.builder().amount(BigDecimal.valueOf(10)).currency("MYR").build()
            def payload = HoldLimitExceededBalanceReservationNotificationTemplate.HoldLimitExceededNotificationPayload.builder()
                .profileId(profileId)
                .userId(userId)
                .launchpadTaskId(launchpadTaskId)
                .transferId(transferId)
                .reservationAmount(reservationAmount)
                .reservationCurrency(reservationCurrency)
                .limitAmount(limitAmount)
                .excessAmount(excessAmount)
                .notificationId("myr-limit-transfer-requires-action")
                .build()
        when:
            def command = notificationHandlerService.buildNotificationCommandForBalanceReservation(payload)
        then:
            command.notificationId == "myr-limit-transfer-requires-action"
            command.payload.action_urn == "https://wise.com/app-link?urn=urn%3Awise%3Adynamic-flow%3F%3Dpath%3D%252Fv1%252Fprofiles%252F10%252Fhold-limit-remediation%252Fflow%253FlaunchpadTaskId%253D11%2526transferId%253D12"
            command.payload.transfer.target.amount == reservationAmount.toString()
            command.payload.transfer.target.currency == reservationCurrency.toString()
            command.payload.limitAmount == limitAmount
            command.payload.excessAmount == excessAmount
            command.userId == userId
    }

    def "ActionRequiredToReleaseReservation notification handles null limitAmount and excessAmount for backward compatibility"() {
        given:
            def profileId = 10L
            def userId = 11L
            def launchpadTaskId = 11L
            def reservationAmount = BigDecimal.TEN
            def reservationCurrency = SiteCurrency.MYR
            def payload = HoldLimitExceededBalanceReservationNotificationTemplate.HoldLimitExceededNotificationPayload.builder()
                .profileId(profileId)
                .userId(userId)
                .launchpadTaskId(launchpadTaskId)
                .reservationAmount(reservationAmount)
                .reservationCurrency(reservationCurrency)
                .limitAmount(null)
                .excessAmount(null)
                .notificationId("myr-limit-transfer-requires-action")
                .build()
        when:
            def command = notificationHandlerService.buildNotificationCommandForBalanceReservation(payload)
        then:
            command.notificationId == "myr-limit-transfer-requires-action"
            command.payload.action_urn == "https://wise.com/app-link?urn=urn%3Awise%3Adynamic-flow%3F%3Dpath%3D%252Fv1%252Fprofiles%252F10%252Fhold-limit-remediation%252Fflow%253FlaunchpadTaskId%253D11"
            command.payload.transfer.target.amount == reservationAmount.toString()
            command.payload.transfer.target.currency == reservationCurrency.toString()
            !command.payload.containsKey("limitAmount")
            !command.payload.containsKey("excessAmount")
            command.userId == userId
    }
}
