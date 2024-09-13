package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferPipeline
import com.transferwise.autotransfer.model.ExcessMoneyTransferEvent
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.EventFactory.aDepositEvent

class ExcessMoneyTransferTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private ExcessMoneyTransferTaskProcessor processor

    def setup() {
        processor = new ExcessMoneyTransferTaskProcessor()
        processor.excessMoneyTransferPipeline = Mock(ExcessMoneyTransferPipeline)
    }

    def "ExcessMoneyTransferTask processes DepositEvent"() {
        given:
            def event = aDepositEvent()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.EXCESS_MONEY_TRANSFER,
                    data: eventBytes)
        when:
            processor.process(task)
        then:
            1 * processor.excessMoneyTransferPipeline.process(*_)
    }

    def "ExcessMoneyTransferTask processes ExcessMoneyTransferEvent"() {
        given:
            def event = ExcessMoneyTransferEvent.builder()
                    .eventTriggerProfileId(10L)
                    .excessMoneyProfileId(20L)
                    .eventTriggerCurrency(SiteCurrency.SGD)
                    .build()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.EXCESS_MONEY_TRANSFER,
                    data: eventBytes)
        when:
            processor.process(task)
        then:
            1 * processor.excessMoneyTransferPipeline.process(*_)
    }
}
