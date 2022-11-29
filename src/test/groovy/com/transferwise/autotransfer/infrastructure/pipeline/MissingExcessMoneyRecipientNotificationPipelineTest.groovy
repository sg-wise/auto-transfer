package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.usersecurity.FakeUserSecurityClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.service.messaging.notification.Notification
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.handler.MissingExcessMoneyRecipientNotificationTaskHandler
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor
import com.transferwise.common.context.TwContextClockHolder
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.tasks.domain.Task
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.MoneyValue
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleGivenCurrency

class MissingExcessMoneyRecipientNotificationPipelineTest extends Specification {

    MissingExcessMoneyRecipientNotificationPipeline missingExcessMoneyRecipientNotificationPipeline

    MissingExcessMoneyRecipientNotificationTaskHandler missingExcessMoneyRecipientNotificationTaskHandler

    @Autowired
    MissingExcessMoneyRecipientNotificationTaskProcessor missingExcessMoneyRecipientNotificationTaskProcessor

    def setup() {
        missingExcessMoneyRecipientNotificationPipeline = new MissingExcessMoneyRecipientNotificationPipeline()
        missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        missingExcessMoneyRecipientNotificationPipeline.notificationService = Mock(NotificationService)
        missingExcessMoneyRecipientNotificationPipeline.notificationClient = Mock(INotificationServiceClient)
        missingExcessMoneyRecipientNotificationPipeline.profileClient = Mock(FakeProfileClient)
        missingExcessMoneyRecipientNotificationPipeline.userSecurityClient = Mock(FakeUserSecurityClient)

        missingExcessMoneyRecipientNotificationTaskHandler = new MissingExcessMoneyRecipientNotificationTaskHandler(missingExcessMoneyRecipientNotificationTaskProcessor)
    }

    def "missing excess money recipient notification pipeline skips notifications for profiles without excess money or recipient added"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(depositEvent, UUID.randomUUID(), 1L)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> null
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
    }

    def "missing excess money recipient notification pipeline sends notification to customer when excess money and no recipient"() {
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
                throw new MissingExcessMoneyRecipientException(depositEvent.getProfileId(), new ExcessMoney(getDefaultTestRuleForSingapore(), excessAmount))
            }
            1 * missingExcessMoneyRecipientNotificationPipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
            0 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(_)
            thrown(MissingExcessMoneyRecipientException)
    }

    @Unroll
    def "missing excess money recipient notification pipeline after 3rd attempt correct behaviour"() {
        given:
            Map<SiteCurrency, Country> mapCurrencyToCountry = Map.of(SiteCurrency.SGD, Country.SG, SiteCurrency.JPY, Country.JP, SiteCurrency.MYR, Country.MY)
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000L), currency)
            Profile profile = new PersonalProfile(
                    id: depositEvent.getProfileId(),
                    userId: 2L
            )
            String slackMessage = String.format(
                    "Customer total balance has gone over limit and %d email notifications have been sent. Auto-Deactivation: Succeeded.\nPlease action on user account %s and profile ID %s",
                    MissingExcessMoneyRecipientNotificationPipeline.MAX_EMAIL_TRIES,
                    NotificationService.getFriendlyUserString(profile.getUserId()),
                    NotificationService.getFriendlyProfileString(depositEvent.getProfileId()))

            Notification notification = Notification.builder()
                    .username("auto-transfer")
                    .channel(String.format("#%s-balance-limit-cs-handling", mapCurrencyToCountry.get(currency).name().toLowerCase()))
                    .text(slackMessage)
                    .build()
        when:
            missingExcessMoneyRecipientNotificationPipeline.process(depositEvent, UUID.randomUUID(), 3L)
        then:
            1 * missingExcessMoneyRecipientNotificationPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> {
                throw new MissingExcessMoneyRecipientException(depositEvent.getProfileId(), new ExcessMoney(getDefaultTestRuleGivenCurrency(currency), excessAmount))
            }
            1 * missingExcessMoneyRecipientNotificationPipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationClient.sendNotification(_)
            1 * missingExcessMoneyRecipientNotificationPipeline.notificationService.notify(notification)

            if (shouldDeactivate) {
                1 * missingExcessMoneyRecipientNotificationPipeline.userSecurityClient.addDeactivation(*_)
            } else {
                0 * missingExcessMoneyRecipientNotificationPipeline.userSecurityClient.addDeactivation(*_)
            }
            // since we mark task as done after 3rd attempt
            notThrown(MissingExcessMoneyRecipientException)
        where:
            currency         | shouldDeactivate
            SiteCurrency.SGD | true
            SiteCurrency.JPY | false
            SiteCurrency.MYR | true
    }

    @Unroll
    def "missing excess money recipient notifs task handler correct retry policy"() {
        given:
            TwContextClockHolder.setClock(Clock.fixed(LocalDateTime.of(LocalDate.of(1996, 1, 1), LocalTime.of(14, 0)).toInstant(ZoneOffset.UTC), ZoneOffset.UTC))
            def handler = new MissingExcessMoneyRecipientNotificationTaskHandler(missingExcessMoneyRecipientNotificationTaskProcessor);
            def task = new Task()
            task.processingTriesCount = retriesCount

            def retryPolicy = handler.getRetryPolicy(task)
        when:
            def retryTime = retryPolicy.getRetryTime(task, Mock(Throwable))
        then:
            if (retriesCount < missingExcessMoneyRecipientNotificationPipeline.MAX_EMAIL_TRIES) {
                retryTime == ZonedDateTime.of(1996, 1, expectedDay, 14, 0, 0, 0, ZoneId.of("Asia/Singapore"))
            } else {
                retryTime == null
            }
        where:
            retriesCount | expectedDay
            1            | 2
            2            | 8
            3            | null
    }
}
