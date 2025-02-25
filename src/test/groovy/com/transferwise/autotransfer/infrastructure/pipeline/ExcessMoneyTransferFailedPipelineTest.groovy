package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.EventFactory.aExcessMoneyTransferFailedEvent
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleGivenCurrency

class ExcessMoneyTransferFailedPipelineTest extends Specification {

    ExcessMoneyTransferFailedPipeline excessMoneyTransferFailedPipeline

    def setup() {
        excessMoneyTransferFailedPipeline = new ExcessMoneyTransferFailedPipeline(
                Mock(ExcessMoneyTransferService),
                new NotificationHandlerService(),
                Mock(INotificationServiceClient),
                Mock(NotificationService),
                Mock(BalanceLimitService),
                Mock(FeatureServiceClient)
        )
    }

    def "excessMoneyTransferFailedPipeline skips profiles without excess money"() {
        given:
            def event = aExcessMoneyTransferFailedEvent()
            def processingTriesCount = 1
        when:
            excessMoneyTransferFailedPipeline.process(event.getExcessMoneyProfileId(), 
                    event.getEventTriggerCurrency(),
                    processingTriesCount)
        then:
            1 * excessMoneyTransferFailedPipeline.excessMoneyTransferService.getExcessMoneyTransfer(event.getExcessMoneyProfileId(), event.getEventTriggerCurrency()) >> Optional.empty()
            0 * excessMoneyTransferFailedPipeline.notificationClient.sendNotification(_)
            0 * excessMoneyTransferFailedPipeline.balanceLimitService.performDeactivationIfEligible(_, _)
    }

    def "excessMoneyTransferFailedPipeline does not send notification for countries not in COUNTRIES_TO_DEACTIVATE_ON_EXCESS_TRANSFER_FAILED"() {
        given:
            def event = aExcessMoneyTransferFailedEvent(SiteCurrency.JPY)
            def processingTriesCount = 1
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: event.getExcessMoneyProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleGivenCurrency(SiteCurrency.JPY), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.JPY), ProfileFactory.aProfileWithProperties([id: event.getExcessMoneyProfileId()])),
                    excessMoneyAccountModel,
                    recipientId)
        when:
            excessMoneyTransferFailedPipeline.process(event.getExcessMoneyProfileId(),
                    event.getEventTriggerCurrency(),
                    processingTriesCount)
        then:
            1 * excessMoneyTransferFailedPipeline.excessMoneyTransferService.getExcessMoneyTransfer(event.getExcessMoneyProfileId(), event.getEventTriggerCurrency()) >> Optional.of(excessMoneyTransfer)
            0 * excessMoneyTransferFailedPipeline.featureServiceClient.isEnabledForProfile(ExcessMoneyTransferFailedPipeline.EXCESS_TRANSFER_FAILED_DEACTIVATION, event.getExcessMoneyProfileId())
            0 * excessMoneyTransferFailedPipeline.notificationClient.sendNotification(_)
            0 * excessMoneyTransferFailedPipeline.balanceLimitService.performDeactivationIfEligible(_, _)
    }

    def "excessMoneyTransferFailedPipeline sends notification to get customers to withdraw excess money on 1st process"() {
        given:
            def event = aExcessMoneyTransferFailedEvent(limitCurrency)
            def processingTriesCount = 1
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: event.getExcessMoneyProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleGivenCurrency(limitCurrency), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, limitCurrency), ProfileFactory.aProfileWithProperties([id: event.getExcessMoneyProfileId()])),
                    excessMoneyAccountModel,
                    recipientId)
        when:
            excessMoneyTransferFailedPipeline.process(event.getExcessMoneyProfileId(),
                    event.getEventTriggerCurrency(),
                    processingTriesCount)
        then:
            1 * excessMoneyTransferFailedPipeline.excessMoneyTransferService.getExcessMoneyTransfer(event.getExcessMoneyProfileId(), event.getEventTriggerCurrency()) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferFailedPipeline.featureServiceClient.isEnabledForProfile(ExcessMoneyTransferFailedPipeline.EXCESS_TRANSFER_FAILED_DEACTIVATION, event.getExcessMoneyProfileId()) >> featureEnabled
            notificationSent * excessMoneyTransferFailedPipeline.notificationClient.sendNotification({
                it.notificationId == notificationId
                it.profileId == event.getExcessMoneyProfileId()
            })
            0 * excessMoneyTransferFailedPipeline.balanceLimitService.performDeactivationIfEligible(_, _)
            thrown(ExcessMoneyTransferFailedException)
        where:
            limitCurrency    | featureEnabled | notificationId                           || notificationSent
            SiteCurrency.SGD | true           | "sg-hold-excess-money-restriction-alert" || 1
            SiteCurrency.SGD | false          | "sg-hold-excess-money-restriction-alert" || 0
            SiteCurrency.MYR | true           | "balance-limit-exceed-reminder"          || 1
            SiteCurrency.MYR | false          | "balance-limit-exceed-reminder"          || 0
    }

    def "excessMoneyTransferFailedPipeline deactivates customers on 2nd process"() {
        given:
            def event = aExcessMoneyTransferFailedEvent(limitCurrency)
            def processingTriesCount = 2
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: event.getExcessMoneyProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleGivenCurrency(limitCurrency), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, limitCurrency), ProfileFactory.aProfileWithProperties([id: event.getExcessMoneyProfileId()])),
                    excessMoneyAccountModel,
                    recipientId)
        when:
            excessMoneyTransferFailedPipeline.process(event.getExcessMoneyProfileId(),
                    event.getEventTriggerCurrency(),
                    processingTriesCount)
        then:
            1 * excessMoneyTransferFailedPipeline.excessMoneyTransferService.getExcessMoneyTransfer(event.getExcessMoneyProfileId(), event.getEventTriggerCurrency()) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferFailedPipeline.featureServiceClient.isEnabledForProfile(ExcessMoneyTransferFailedPipeline.EXCESS_TRANSFER_FAILED_DEACTIVATION, event.getExcessMoneyProfileId()) >> featureEnabled
            0 * excessMoneyTransferFailedPipeline.notificationClient.sendNotification(_)
            balanceDeactivated * excessMoneyTransferFailedPipeline.balanceLimitService.performDeactivationIfEligible(excessMoneyTransfer.excessMoney, true)
        where:
            limitCurrency    | featureEnabled || balanceDeactivated
            SiteCurrency.SGD | true           || 1
            SiteCurrency.SGD | false          || 0
            SiteCurrency.MYR | true           || 1
            SiteCurrency.MYR | false          || 0
    }
}
