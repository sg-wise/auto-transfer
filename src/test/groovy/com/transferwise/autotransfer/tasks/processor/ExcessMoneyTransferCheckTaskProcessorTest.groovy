package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferCheckPipeline
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.EventFactory.aExcessMoneyTransferCheckEvent

class ExcessMoneyTransferCheckTaskProcessorTest extends Specification {
    
    private ObjectMapper mapper = TestObjectMapper.instance
    private ExcessMoneyTransferCheckTaskProcessor processor

    def setup() {
        processor = new ExcessMoneyTransferCheckTaskProcessor(
                Mock(ExcessMoneyTransferCheckPipeline))
    }

    def "ExcessMoneyTransferCheckTaskProcessor processes ExcessMoneyTransferCheckEvent"() {
        given:
            def event = aExcessMoneyTransferCheckEvent()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.EXCESS_MONEY_TRANSFER_CHECK,
                    data: eventBytes)
        when:
            def result = processor.process(task)
        then:
            1 * processor.excessMoneyTransferCheckPipeline.process(*_)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }
    
    def "process results in COMMIT_AND_RETRY when event is processed with error"() {
        given:
            def event = aExcessMoneyTransferCheckEvent()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.EXCESS_MONEY_TRANSFER_CHECK,
                    data: eventBytes)
        when:
            def result = processor.process(task)
        then:
            1 * processor.excessMoneyTransferCheckPipeline.process(*_) >> { throw new RuntimeException() }
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
