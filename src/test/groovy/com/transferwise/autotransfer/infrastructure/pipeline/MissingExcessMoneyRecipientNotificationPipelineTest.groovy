package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.systemOption.FakeSystemOptionService
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.balance.api.event.v2.DepositEvent
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.notifications.apiclient.clients.sqs.NotificationServiceSQSClient
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import spock.lang.Specification

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class MissingExcessMoneyRecipientNotificationPipelineTest extends Specification {

    MissingExcessMoneyRecipientNotificationPipeline missingExcessMoneyRecipientNotificationPipeline;
    ISystemOptionService systemOptionService

    def setup() {
        missingExcessMoneyRecipientNotificationPipeline = new MissingExcessMoneyRecipientNotificationPipeline();
        missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        missingExcessMoneyRecipientNotificationPipeline.notificationService = Mock(NotificationService)
        missingExcessMoneyRecipientNotificationPipeline.notificationServiceClient = Mock(NotificationServiceSQSClient)
        missingExcessMoneyRecipientNotificationPipeline.profileClient = Mock(FakeProfileClient)
        systemOptionService = new FakeSystemOptionService()
    }

    def "missing excess money recipient notification pipeline skips notifications for profiles without excess money or recipient added"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(depositEvent, UUID.randomUUID(), 1L)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> null
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationServiceClient.createMessage(_)
    }

    def "missing excess money recipient notification pipeline sends notification to customer when excess money and no recipient"(){
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000L), SiteCurrency.SGD)
            Profile profile = new PersonalProfile(
                    id: depositEvent.getProfileId(),
                    userId: 2L
            )
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(depositEvent, UUID.randomUUID(), 1L)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> {
                throw new MissingExcessMoneyRecipientException(depositEvent.getProfileId(), new ExcessMoney(getDefaultTestRuleForSingapore(systemOptionService), excessAmount))
            }
            1 * missingExcessMoneyRecipientNotificationPipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationServiceClient.createMessage(_)
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(_)
            thrown(MissingExcessMoneyRecipientException)
    }

    def "missing excess money recipient notification pipeline after 3rd attempt also sends slack notification when excess money and no recipient"(){
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000L), SiteCurrency.SGD)
            Profile profile = new PersonalProfile(
                    id: depositEvent.getProfileId(),
                    userId: 2L
            )
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(depositEvent, UUID.randomUUID(), 3L)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> {
                throw new MissingExcessMoneyRecipientException(depositEvent.getProfileId(), new ExcessMoney(getDefaultTestRuleForSingapore(systemOptionService), excessAmount))
            }
            1 * missingExcessMoneyRecipientNotificationPipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationServiceClient.createMessage(_)
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(_)
            // since we mark task as done after 3rd attempt
            notThrown(MissingExcessMoneyRecipientException)
    }
}
