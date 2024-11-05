package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.pipeline.MissingExcessMoneyRecipientNotificationPipeline
import com.transferwise.autotransfer.model.MissingExcessMoneyRecipientNotificationEvent
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.EventFactory.aDepositEvent

class MissingExcessMoneyRecipientNotificationTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private MissingExcessMoneyRecipientNotificationTaskProcessor processor

    def setup() {
        processor = new MissingExcessMoneyRecipientNotificationTaskProcessor()
        processor.missingExcessMoneyRecipientNotificationPipeline = Mock(MissingExcessMoneyRecipientNotificationPipeline)
    }

    def "MissingExcessMoneyRecipientNotificationTaskProcessor processes DepositEvent"() {
        given:
            def event = aDepositEvent()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION,
                    data: eventBytes)
        when:
            processor.process(task)
        then:
            1 * processor.missingExcessMoneyRecipientNotificationPipeline.process(*_)
    }

    def "MissingExcessMoneyRecipientNotificationTaskProcessor processes MissingExcessMoneyRecipientNotificationEvent"() {
        given:
            def event = MissingExcessMoneyRecipientNotificationEvent.builder()
                    .eventProfileId(10L)
                    .excessMoneyProfileId(20L)
                    .eventCurrency(SiteCurrency.SGD)
                    .shouldDeactivateImmediately(true)
                    .build()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION,
                    data: eventBytes, processingTriesCount: 1)
        when:
            processor.process(task)
        then:
            1 * processor.missingExcessMoneyRecipientNotificationPipeline.process(event.getEventProfileId(), event.getExcessMoneyProfileId(), event.getEventCurrency(), 1, true)
    }

    def "MissingExcessMoneyRecipientNotificationTaskProcessor processes MissingExcessMoneyRecipientNotificationEvent old format"() {
        given:
            def event = '{"eventProfileId":10, "excessMoneyProfileId":20, "eventCurrency":"SGD"}'
            byte[] eventBytes = event.getBytes()
            def task = new Task(type: TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION,
                data: eventBytes, processingTriesCount: 1)
        when:
            processor.process(task)
        then:
            1 * processor.missingExcessMoneyRecipientNotificationPipeline.process(10, 20, SiteCurrency.SGD , 1, false)
    }
}
