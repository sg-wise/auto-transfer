package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingStopCommand
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification
import spock.lang.Unroll

class StopJpyLadUnusedFundsTrackingTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private JpyLadUnusedFundsTrackingRecordService trackingRecordService = Mock()
    private StopJpyLadUnusedFundsTrackingTaskProcessor processor

    def setup() {
        processor = new StopJpyLadUnusedFundsTrackingTaskProcessor(trackingRecordService)
    }

    def "should close tracking with FUNDS_USED reason"() {
        given: "a task with FUNDS_USED stop reason"
            def profileId = 123L
            def command = new JpyLadUnusedFundsTrackingStopCommand(
                profileId,
                JpyLadUnusedFundsTrackingStopCommand.StopReason.FUNDS_USED
            )
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "STOP_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "task is processed"
            def result = processor.process(task)

        then: "tracking is closed with funds used"
            1 * trackingRecordService.closeTrackingFundsUsed(profileId)
            0 * trackingRecordService.closeTrackingNewReceive(_)
            0 * trackingRecordService.startTracking(_)
        and: "task completes successfully"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "should close old tracking and start new tracking with NEW_RECEIVE reason"() {
        given: "a task with NEW_RECEIVE stop reason"
            def profileId = 456L
            def command = new JpyLadUnusedFundsTrackingStopCommand(
                profileId,
                JpyLadUnusedFundsTrackingStopCommand.StopReason.NEW_RECEIVE
            )
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "STOP_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "task is processed"
            def result = processor.process(task)

        then: "old tracking is closed with new receive"
            1 * trackingRecordService.closeTrackingNewReceive(profileId)
        and: "new tracking is started"
            1 * trackingRecordService.startTracking(profileId)
        and: "funds used close is not called"
            0 * trackingRecordService.closeTrackingFundsUsed(_)
        and: "task completes successfully"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    @Unroll
    def "should handle exceptions and retry for stop reason #stopReason"() {
        given: "a task with stop reason"
            def profileId = 789L
            def command = new JpyLadUnusedFundsTrackingStopCommand(profileId, stopReason)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "STOP_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "task processing throws exception"
            def result = processor.process(task)

        then: "service throws exception"
            1 * trackingRecordService."${expectedMethod}"(profileId) >> { throw new RuntimeException("Database error") }
        and: "task is marked for retry"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY

        where:
            stopReason                                                  | expectedMethod
            JpyLadUnusedFundsTrackingStopCommand.StopReason.FUNDS_USED | "closeTrackingFundsUsed"
            JpyLadUnusedFundsTrackingStopCommand.StopReason.NEW_RECEIVE | "closeTrackingNewReceive"
    }

    def "should handle exception during startTracking for NEW_RECEIVE"() {
        given: "a task with NEW_RECEIVE stop reason"
            def profileId = 999L
            def command = new JpyLadUnusedFundsTrackingStopCommand(
                profileId,
                JpyLadUnusedFundsTrackingStopCommand.StopReason.NEW_RECEIVE
            )
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "STOP_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "startTracking throws exception"
            def result = processor.process(task)

        then: "closeTrackingNewReceive succeeds"
            1 * trackingRecordService.closeTrackingNewReceive(profileId)
        and: "startTracking throws exception"
            1 * trackingRecordService.startTracking(profileId) >> { throw new RuntimeException("Start tracking failed") }
        and: "task is marked for retry"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
