package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferFailedException
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferFailedPipeline
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.factory.EventFactory.aExcessMoneyTransferFailedEvent

class ExcessMoneyTransferFailedTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private ExcessMoneyTransferFailedTaskProcessor processor

    def setup() {
        processor = new ExcessMoneyTransferFailedTaskProcessor(
                Mock(ExcessMoneyTransferFailedPipeline))
    }

    def "ExcessMoneyTransferFailedTaskProcessor processes ExcessMoneyTransferFailedEvent"() {
        given:
            def event = aExcessMoneyTransferFailedEvent()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.EXCESS_MONEY_TRANSFER_FAILED,
                    data: eventBytes)
        when:
            def result = processor.process(task)
        then:
            1 * processor.excessMoneyTransferFailedPipeline.process(*_)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    @Unroll
    def "process results in COMMIT_AND_RETRY when event is processed with error"() {
        given:
            def event = aExcessMoneyTransferFailedEvent()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.EXCESS_MONEY_TRANSFER_FAILED,
                    data: eventBytes)
        when:
            def result = processor.process(task)
        then:
            1 * processor.excessMoneyTransferFailedPipeline.process(*_) >> { throw exception }
            result.resultCode == expectedResultCode
        where:
            exception                                     || expectedResultCode
            new ExcessMoneyTransferFailedException("msg") || ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
            new RuntimeException()                        || ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
