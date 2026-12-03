package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class StartHoldLimitRemediationDelayedTaskProcessorTest extends Specification {

    def tasksService = Mock(ITasksService)
    def getExcessMoney = Mock(GetExcessMoney)
    def processor = new StartHoldLimitRemediationDelayedTaskProcessor(tasksService, getExcessMoney)
    def jsonConverter = DefaultJsonConverter.instance()
    def requests = []
    def excessMoney

    def setup() {
        def amount = new MoneyValue(1000G, SiteCurrency.SGD)
        excessMoney = Optional.of(new ExcessMoney(null, amount, amount, null))
        getExcessMoney.execute(50887803L) >> { excessMoney }
        tasksService.addTask(_) >> { ITasksService.AddTaskRequest request ->
            requests.add(request)
            new ITasksService.AddTaskResponse().setResult(ITasksService.AddTaskResponse.Result.OK)
        }
    }

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    @Unroll
    def "schedules Singapore remediation at #expectedRunTime for an event at #eventTime"() {
        given:
            ClockHolder.setClock(Clock.fixed(Instant.parse(eventTime), ZoneId.of("UTC")))
        when:
            def result = processor.process(remediationTask())
        then:
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
            requests.size() == 1
            def request = requests.first()
            request.type == TaskType.START_HOLD_LIMIT_REMEDIATION.name()
            request.runAfterTime == ZonedDateTime.parse(expectedRunTime)
            def command = jsonConverter.toObject(request.data, StartHoldLimitRemediationCommand)
            command.profileId() == 50887803L
            command.launchpadTaskAmountValue() == 1000G
            command.launchpadTaskAmountCurrency() == SiteCurrency.SGD
            command.transferId() == 123L
            command.depositEventBalanceId() == 456L
            command.depositEventGroupId() == 789L
            command.reservationIdempotencyId() == request.taskId.toString()
        where:
            eventTime                        | expectedRunTime
            "2026-11-17T15:14:59Z"            | "2026-11-17T23:15:00+08:00[Asia/Singapore]"
            "2026-11-17T15:15:00Z"            | "2026-11-17T23:15:00+08:00[Asia/Singapore]"
            "2026-11-17T15:15:00.000000001Z"  | "2026-11-18T23:15:00+08:00[Asia/Singapore]"
            "2026-11-17T15:47:03Z"            | "2026-11-18T23:15:00+08:00[Asia/Singapore]"
            "2026-11-17T16:00:00Z"            | "2026-11-18T23:15:00+08:00[Asia/Singapore]"
            "2026-12-31T15:47:00Z"            | "2027-01-01T23:15:00+08:00[Asia/Singapore]"
    }

    def "late deposit uses the next day's task instead of the completed same-day task"() {
        when: "a deposit schedules today's reservation"
            processAt("2026-11-17T10:00:00Z")
        and: "another deposit arrives after the reservation cutoff"
            processAt("2026-11-17T15:47:03Z")
        and: "a deposit arrives the following Singapore morning"
            processAt("2026-11-18T02:00:00Z")
        then:
            requests.size() == 3
            requests[0].taskId.toString() == "4eb639fe-748e-3030-aeed-7ec681f8e5e1"
            requests[1].taskId.toString() == "0af0d95b-991f-3a44-9cdb-b06b566c49da"
            requests[1].taskId == requests[2].taskId
            requests[1].runAfterTime == requests[2].runAfterTime
    }

    def "does not schedule remediation when the profile has no excess money"() {
        given:
            excessMoney = Optional.empty()
        when:
            def result = processor.process(remediationTask())
        then:
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
            requests.empty
    }

    private void processAt(String instant) {
        ClockHolder.setClock(Clock.fixed(Instant.parse(instant), ZoneId.of("UTC")))
        assert processor.process(remediationTask()).resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    private Task remediationTask() {
        def command = new StartHoldLimitRemediationCommand(50887803L, 1000G, SiteCurrency.SGD, 123L, 456L, 789L, "deposit-event")
        new Task(type: TaskType.START_HOLD_LIMIT_REMEDIATION_DELAYED.name(), data: jsonConverter.fromObjectToBytes(command))
    }
}
