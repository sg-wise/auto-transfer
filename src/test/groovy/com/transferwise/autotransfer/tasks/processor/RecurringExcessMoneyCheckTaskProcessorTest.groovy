package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.pipeline.RecurringExcessMoneyCheckPipeline
import com.transferwise.autotransfer.model.RecurringExcessMoneyEvent
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import com.wise.balance.interfaces.event.v2.DepositEvent
import spock.lang.Specification

import java.time.Instant

import static com.transferwise.autotransfer.factory.EventFactory.aDepositEvent

class RecurringExcessMoneyCheckTaskProcessorTest extends Specification {


    private ObjectMapper mapper = TestObjectMapper.instance
    private RecurringExcessMoneyCheckTaskProcessor processor

    def setup() {
        processor = new RecurringExcessMoneyCheckTaskProcessor()
        processor.pipeline = Mock(RecurringExcessMoneyCheckPipeline)
        processor.jsonConverter = Mock(JsonConverter)
    }

    def "ExcessMoneyTransferTask processes DepositEvent"() {
        given:
            def event = aDepositEvent()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.RECURRING_EXCESS_MONEY_CHECK,
                    data: eventBytes)
        when:
            processor.process(task)
        then:
            1 * processor.jsonConverter.toObject(eventBytes, DepositEvent.class) >> event
            1 * processor.pipeline.process(*_)
    }

    def "ExcessMoneyTransferTask processes ExcessMoneyTransferEvent"() {
        given:
            def event = RecurringExcessMoneyEvent.builder()
                    .depositProfileId(10L)
                    .depositCurrency(SiteCurrency.SGD)
                    .depositCreationTime(Instant.now())
                    .build()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.RECURRING_EXCESS_MONEY_CHECK,
                    data: eventBytes)
        when:
            processor.process(task)
        then:
            1 * processor.jsonConverter.toObject(eventBytes, RecurringExcessMoneyEvent.class) >> event
            1 * processor.pipeline.process(*_)
    }
}
