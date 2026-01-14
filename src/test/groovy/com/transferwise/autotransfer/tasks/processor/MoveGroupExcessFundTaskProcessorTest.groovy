package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.service.grouplimit.MoveGroupExcessFunds
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification
import spock.lang.Unroll

class MoveGroupExcessFundTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private MoveGroupExcessFundTaskProcessor processor
    private MoveGroupExcessFunds moveGroupExcessFunds

    def setup() {
        moveGroupExcessFunds = Mock(MoveGroupExcessFunds)
        processor = new MoveGroupExcessFundTaskProcessor(moveGroupExcessFunds)
    }

    def "MoveGroupExcessFundTask processes command successfully with all parameters"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def command = new MoveGroupExcessFundCommand(profileId, balanceId, groupId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: TaskType.MOVE_GROUP_EXCESS_FUND.name(),
                    data: commandBytes)
        when:
            def result = processor.process(task)
        then:
            1 * moveGroupExcessFunds.execute(profileId, balanceId, groupId)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "MoveGroupExcessFundTask processes command successfully with null groupId"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def command = new MoveGroupExcessFundCommand(profileId, balanceId, null)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: TaskType.MOVE_GROUP_EXCESS_FUND.name(),
                    data: commandBytes)
        when:
            def result = processor.process(task)
        then:
            1 * moveGroupExcessFunds.execute(profileId, balanceId, null)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "MoveGroupExcessFundTask returns COMMIT_AND_RETRY when exception occurs"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def command = new MoveGroupExcessFundCommand(profileId, balanceId, groupId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: TaskType.MOVE_GROUP_EXCESS_FUND.name(),
                    data: commandBytes)
        when:
            def result = processor.process(task)
        then:
            1 * moveGroupExcessFunds.execute(profileId, balanceId, groupId) >> { throw new RuntimeException("Test exception") }
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}

