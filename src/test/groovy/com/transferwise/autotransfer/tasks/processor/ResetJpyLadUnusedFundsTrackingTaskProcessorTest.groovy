package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingResetCommand
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class ResetJpyLadUnusedFundsTrackingTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private JpyLadUnusedFundsTrackingRecordService trackingRecordService = Mock()
    private ResetJpyLadUnusedFundsTrackingTaskProcessor processor

    def setup() {
        processor = new ResetJpyLadUnusedFundsTrackingTaskProcessor(trackingRecordService)
    }

    def "should close old tracking and start new tracking"() {
        given: "a task to reset tracking"
            def profileId = 456L
            def command = new JpyLadUnusedFundsTrackingResetCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "RESET_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "task is processed"
            def result = processor.process(task)

        then: "old tracking is closed with new receive"
            1 * trackingRecordService.closeTrackingNewReceive(profileId)
        and: "new tracking is started"
            1 * trackingRecordService.startTracking(profileId)
        and: "task completes successfully"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "should handle exception during closeTrackingNewReceive"() {
        given: "a task to reset tracking"
            def profileId = 789L
            def command = new JpyLadUnusedFundsTrackingResetCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "RESET_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "closeTrackingNewReceive throws exception"
            def result = processor.process(task)

        then: "service throws exception"
            1 * trackingRecordService.closeTrackingNewReceive(profileId) >> { throw new RuntimeException("Database error") }
        and: "task is marked for retry"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }

    def "should handle exception during startTracking"() {
        given: "a task to reset tracking"
            def profileId = 999L
            def command = new JpyLadUnusedFundsTrackingResetCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "RESET_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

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
