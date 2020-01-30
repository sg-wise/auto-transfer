package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.balance.api.vo.MoneyValue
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

    def setup() {
        excessCheckTransferPipeline = new ExcessMoneyCheckPipeline()
        excessCheckTransferPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        excessCheckTransferPipeline.tasksService = Mock(ITasksService)
    }

    def cleanup() {
        excessCheckTransferPipeline.clock = Clock.systemUTC()
    }

    def "excess money check pipeline skips profiles without excess money"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessCheckTransferPipeline.process(depositEvent, UUID.randomUUID())
        then:
            1 * excessCheckTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> null
            0 * excessCheckTransferPipeline.tasksService.addTask(_)
    }

    def "excess money check pipeline creates the transfer when needed"() {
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
        when:
            excessCheckTransferPipeline.process(depositEvent, UUID.randomUUID())
        then:
            1 * excessCheckTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> excessMoneyTransfer
            1 * excessCheckTransferPipeline.tasksService.addTask(_)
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
