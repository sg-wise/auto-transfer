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
                    .depositProfileId(10L)
                    .excessMoneyProfileId(20L)
                    .depositCurrency(SiteCurrency.SGD)
                    .build()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION,
                    data: eventBytes)
        when:
            processor.process(task)
        then:
            1 * processor.missingExcessMoneyRecipientNotificationPipeline.process(*_)
    }
}
