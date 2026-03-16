package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingStopCommand
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class StopJpyLadUnusedFundsTrackingTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private JpyLadUnusedFundsTrackingRecordService trackingRecordService = Mock()
    private StopJpyLadUnusedFundsTrackingTaskProcessor processor

    def setup() {
        processor = new StopJpyLadUnusedFundsTrackingTaskProcessor(trackingRecordService)
    }

    def "should close tracking with FUNDS_USED"() {
        given: "a task to stop tracking"
            def profileId = 123L
            def command = new JpyLadUnusedFundsTrackingStopCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "STOP_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "task is processed"
            def result = processor.process(task)

        then: "tracking is closed with funds used"
            1 * trackingRecordService.closeTrackingFundsUsed(profileId)
        and: "task completes successfully"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "should handle exceptions and retry"() {
        given: "a task to stop tracking"
            def profileId = 789L
            def command = new JpyLadUnusedFundsTrackingStopCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "STOP_JPY_LAD_UNUSED_FUNDS_TRACKING", data: commandBytes)

        when: "task processing throws exception"
            def result = processor.process(task)

        then: "service throws exception"
            1 * trackingRecordService.closeTrackingFundsUsed(profileId) >> { throw new RuntimeException("Database error") }
        and: "task is marked for retry"
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
