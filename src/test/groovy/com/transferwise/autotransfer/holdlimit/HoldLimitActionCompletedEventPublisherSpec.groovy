package com.transferwise.autotransfer.holdlimit

import com.transferwise.autotransfer.holdlimit.model.HoldLimitActionCompletedEvent
import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import com.transferwise.autotransfer.tasks.KafkaTopics
import spock.lang.Specification

import java.time.Instant

class HoldLimitActionCompletedEventPublisherSpec extends Specification {

    IKafkaHelper kafkaHelper = Mock()
    HoldLimitActionCompletedEventPublisher publisher = new HoldLimitActionCompletedEventPublisher(kafkaHelper)

    def "publish sends hold limit action completed event to configured topic"() {
        given:
            def eventId = UUID.randomUUID()
            def profileId = 123L
            def event = new HoldLimitActionCompletedEvent(
                eventId,
                profileId,
                eventId,
                Instant.parse("2026-06-25T00:00:00Z"),
                HoldLimitActionCompletedEvent.Action.REFUND,
                new HoldLimitActionCompletedEvent.RefundCompletedDetails(987L, 654L, 111L)
            )

        when:
            publisher.publish(event)

        then:
            1 * kafkaHelper.sendTransactionalJsonMessage(
                KafkaTopics.AUTO_TRANSFER_OUT_HOLD_LIMIT_ACTION_COMPLETED,
                event,
                profileId.toString(),
                eventId
            )
    }
}
