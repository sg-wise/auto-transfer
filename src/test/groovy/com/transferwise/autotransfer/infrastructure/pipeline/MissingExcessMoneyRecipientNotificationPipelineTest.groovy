package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.service.messaging.notification.Notification
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.handler.MissingExcessMoneyRecipientNotificationTaskHandler
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.domain.Country
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleGivenCurrency

class MissingExcessMoneyRecipientNotificationPipelineTest extends Specification {

    MissingExcessMoneyRecipientNotificationPipeline missingExcessMoneyRecipientNotificationPipeline

    MissingExcessMoneyRecipientNotificationTaskHandler missingExcessMoneyRecipientNotificationTaskHandler

    MissingExcessMoneyRecipientNotificationTaskProcessor missingExcessMoneyRecipientNotificationTaskProcessor

    def setup() {
        missingExcessMoneyRecipientNotificationPipeline = new MissingExcessMoneyRecipientNotificationPipeline()
        missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        missingExcessMoneyRecipientNotificationPipeline.notificationService = Mock(NotificationService)
        missingExcessMoneyRecipientNotificationPipeline.notificationClient = Mock(INotificationServiceClient)
        missingExcessMoneyRecipientNotificationPipeline.balanceLimitService = Mock(BalanceLimitService)
        missingExcessMoneyRecipientNotificationPipeline.notificationHandlerService = new NotificationHandlerService()
        missingExcessMoneyRecipientNotificationPipeline.systemOptionService = Mock(ISystemOptionService)
        missingExcessMoneyRecipientNotificationPipeline.systemOptionService.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true) >> true

        missingExcessMoneyRecipientNotificationTaskHandler = new MissingExcessMoneyRecipientNotificationTaskHandler(missingExcessMoneyRecipientNotificationTaskProcessor)
    }

    def "disabled Singapore remediation skips the missing-account notification and deactivation"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties(id: 20L, country: Country.SG)
            def excess = new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(100G, SiteCurrency.SGD),
                new MoneyValue(100G, SiteCurrency.SGD), profile)

        when:
            missingExcessMoneyRecipientNotificationPipeline.process(10L, 20L, SiteCurrency.SGD, 1L, true)

        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(10L, SiteCurrency.SGD) >>
                Optional.of(new ExcessMoneyTransfer(excess, null, null))
            1 * missingExcessMoneyRecipientNotificationPipeline.systemOptionService.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true) >> false
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationClient._
            0 * missingExcessMoneyRecipientNotificationPipeline.balanceLimitService._
    }

    def "missing excess money recipient notification pipeline skips notifications for events without excess money"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.SGD
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(profileId, excessMoneyProfileId, depositCurrency, 1L, false)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.empty()
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
    }

    def "missing excess money recipient notification pipeline skips notifications for profiles without excess money"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.SGD
            Profile otherProfile = ProfileFactory.aProfileWithProperties([id: 500L])
        and:
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: null)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), otherProfile),
                excessMoneyAccountModel,
                null)

        when:
            missingExcessMoneyRecipientNotificationPipeline.process(profileId, excessMoneyProfileId, depositCurrency, 1L, false)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
    }

    def "missing excess money recipient notification pipeline skips notifications for profiles with recipientId added"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.SGD
        and:
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: 10L)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId])),
                excessMoneyAccountModel,
                10L)

        when:
            missingExcessMoneyRecipientNotificationPipeline.process(profileId, excessMoneyProfileId, depositCurrency, 1L, false)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
    }

    def "missing excess money recipient notification pipeline on 1st attempt to send reminder email"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.SGD
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000L), SiteCurrency.SGD)
            MoneyValue excessAmountInLimitCurrency = new MoneyValue(BigDecimal.valueOf(1000L), SiteCurrency.SGD)
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L,
                address: new Address(
                    1L, "", "", Country.SG.countryISO2code(), "", "", ""
                ),
            )
            def excessMoney = new ExcessMoney(getDefaultTestRuleForSingapore(), excessAmount, excessAmountInLimitCurrency, profile)
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(profileId, excessMoneyProfileId, depositCurrency, 1L, false)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >>
                Optional.of(new ExcessMoneyTransfer(excessMoney, null, null))
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification({
                it.notificationId == "sg-hold-excess-money-restriction-alert"
                it.profileId == excessMoneyProfileId
            })
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(_)
            thrown(MissingExcessMoneyRecipientException)
    }

    @Unroll
    def "missing excess money recipient notification pipeline on 2nd attempt to mca deactivate"() {
        given:
            Map<SiteCurrency, Country> mapCurrencyToCountry = Map.of(SiteCurrency.SGD, Country.SG, SiteCurrency.JPY, Country.JP, SiteCurrency.MYR, Country.MY)
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.SGD
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000L), depositCurrency)
            MoneyValue excessAmountInLimitCurrency = new MoneyValue(BigDecimal.valueOf(1000L), currency)
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L
            )
            String slackMessage = String.format(
                "Customer total balance has gone over limit and %d email notifications have been sent. Auto-Deactivation: Succeeded.%nPlease action on user account %s and profile ID %s",
                MissingExcessMoneyRecipientNotificationPipeline.MAX_EMAIL_TRIES,
                NotificationService.getFriendlyUserString(profile.getUserId()),
                NotificationService.getFriendlyProfileString(excessMoneyProfileId))

            Notification notification = Notification.builder()
                .username("auto-transfer")
                .channel(String.format("#%s-balance-limit-cs-handling", mapCurrencyToCountry.get(currency).name().toLowerCase()))
                .text(slackMessage)
                .build()
            def excessMoney = new ExcessMoney(getDefaultTestRuleGivenCurrency(currency), excessAmount, excessAmountInLimitCurrency, profile)
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(profileId, excessMoneyProfileId, depositCurrency, 2L, false)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >>
                Optional.of(new ExcessMoneyTransfer(excessMoney, null, null))

            if (shouldDeactivate) {
                1 * missingExcessMoneyRecipientNotificationPipeline.balanceLimitService.performDeactivationIfEligible(excessMoney, false)
                1 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(notification)
            } else {
                0 * missingExcessMoneyRecipientNotificationPipeline.balanceLimitService.performDeactivationIfEligible(_, false)
                0 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(_)
            }

            notThrown(MissingExcessMoneyRecipientException)
        where:
            currency         | shouldDeactivate
            SiteCurrency.SGD | true
            SiteCurrency.JPY | false
            SiteCurrency.MYR | true
    }

    @Unroll
    def "missing excess money recipient notification pipeline with shouldDeactivateImmediately == true will deactivate"() {
        given:
            Map<SiteCurrency, Country> mapCurrencyToCountry = Map.of(SiteCurrency.SGD, Country.SG, SiteCurrency.JPY, Country.JP, SiteCurrency.MYR, Country.MY)
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.SGD
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000L), depositCurrency)
            MoneyValue excessAmountInLimitCurrency = new MoneyValue(BigDecimal.valueOf(1000L), SiteCurrency.SGD)
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L
            )
            String slackMessage = String.format(
                "Customer total balance has gone over limit and %d email notifications have been sent. Auto-Deactivation: Succeeded.%nPlease action on user account %s and profile ID %s",
                MissingExcessMoneyRecipientNotificationPipeline.MAX_EMAIL_TRIES,
                NotificationService.getFriendlyUserString(profile.getUserId()),
                NotificationService.getFriendlyProfileString(excessMoneyProfileId))

            Notification notification = Notification.builder()
                .username("auto-transfer")
                .channel(String.format("#%s-balance-limit-cs-handling", mapCurrencyToCountry.get(SiteCurrency.SGD).name().toLowerCase()))
                .text(slackMessage)
                .build()
            def excessMoney = new ExcessMoney(getDefaultTestRuleGivenCurrency(SiteCurrency.SGD), excessAmount, excessAmountInLimitCurrency, profile)
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(profileId, excessMoneyProfileId, depositCurrency, processingCount as long, true)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >>
                Optional.of(new ExcessMoneyTransfer(excessMoney, null, null))

            1 * missingExcessMoneyRecipientNotificationPipeline.balanceLimitService.performDeactivation(excessMoney, false)
            0 * missingExcessMoneyRecipientNotificationPipeline.balanceLimitService.performDeactivationIfEligible(excessMoney, false)
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(notification)
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
            notThrown(MissingExcessMoneyRecipientException)
        where:
            processingCount << [1L, 2L, 3L]
    }
}
