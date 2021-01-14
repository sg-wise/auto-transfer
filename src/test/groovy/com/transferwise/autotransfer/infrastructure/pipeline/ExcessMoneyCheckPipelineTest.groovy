package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.balance.api.event.v2.DepositEvent
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITasksService
import spock.lang.Specification

import java.time.Clock
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

import static java.time.Instant.*

class ExcessMoneyCheckPipelineTest extends Specification {

    ExcessMoneyCheckPipeline excessCheckTransferPipeline
    FeatureServiceClient featureServiceClient
    String MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE = "missing_external_account_email_notification_feature";

    def setup() {
        excessCheckTransferPipeline = new ExcessMoneyCheckPipeline()
        excessCheckTransferPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        excessCheckTransferPipeline.tasksService = Mock(ITasksService)
        excessCheckTransferPipeline.featureServiceClient = Mock(FeatureServiceClient)
    }

    def cleanup() {
        excessCheckTransferPipeline.clock = Clock.systemUTC()
    }

    def "excess money check pipeline skips profiles without excess money"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessCheckTransferPipeline.process(depositEvent, UUID.randomUUID(), 1L)
        then:
            1 * excessCheckTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> null
            0 * excessCheckTransferPipeline.tasksService.addTask(_)
    }

    def "excess money check pipeline creates the transfer when needed with external account and missing external account email notification feature on"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                    excessMoneyAccountModel,
                    recipientId)
        and:
            excessCheckTransferPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                depositEvent.getProfileId()) >> true
        when:
            excessCheckTransferPipeline.process(depositEvent, UUID.randomUUID(), 1L)
        then:
            1 * excessCheckTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> excessMoneyTransfer
            1 * excessCheckTransferPipeline.tasksService.addTask(_)
    }

    def "excess money check pipeline creates the transfer when needed with external account and missing external account email notification feature off"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                    excessMoneyAccountModel,
                    recipientId)
        and:
            excessCheckTransferPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                    depositEvent.getProfileId()) >> false
        when:
            excessCheckTransferPipeline.process(depositEvent, UUID.randomUUID(), 1L)
        then:
            1 * excessCheckTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> excessMoneyTransfer
            1 * excessCheckTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name())})
    }

    def "excess money check pipeline schedules notification when missing excess money recipient exception is thrown"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        and:
            excessCheckTransferPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                    depositEvent.getProfileId()) >> true
        when:
            excessCheckTransferPipeline.process(depositEvent, UUID.randomUUID(), 1L)
        then:
            1 * excessCheckTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> {throw new MissingExcessMoneyRecipientException(depositEvent.getProfileId(), Mock(MoneyValue))}
            1 * excessCheckTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name())})

    }

    def "getNextDailyTaskTime() returns 3:30pm UTC time"() {
        given:
            ZonedDateTime now = ZonedDateTime.now(ZoneId.of("UTC"))
        when:
            ZonedDateTime nextDailyTaskTime = excessCheckTransferPipeline.getNextDailyTaskTime()
        then:
            nextDailyTaskTime
            nextDailyTaskTime.getHour() == 15
            nextDailyTaskTime.getMinute() == 30
            nextDailyTaskTime.compareTo(now) > 0
    }

    def "shouldRunNow() returns true before midnight Singapore time"() {
        given:
            excessCheckTransferPipeline.clock = Clock.fixed(parse("2020-01-01T15:55:00Z"), ZoneOffset.UTC)
        when:
            boolean shouldRunNow = excessCheckTransferPipeline.shouldRunNow()
        then:
            shouldRunNow
    }

    def "shouldRunNow() returns false after midnight Singapore time"() {
        given:
            excessCheckTransferPipeline.clock = Clock.fixed(parse("2020-01-01T16:05:00Z"), ZoneOffset.UTC)
        when:
            boolean shouldRunNow = excessCheckTransferPipeline.shouldRunNow()
        then:
            !shouldRunNow
    }
}
