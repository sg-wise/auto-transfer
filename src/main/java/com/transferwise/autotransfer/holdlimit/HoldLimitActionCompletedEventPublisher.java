package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.holdlimit.model.HoldLimitActionCompletedEvent;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HoldLimitActionCompletedEventPublisher {

    private final IKafkaHelper kafkaHelper;

    public void publish(HoldLimitActionCompletedEvent event) {
        kafkaHelper.sendTransactionalJsonMessage(
            KafkaTopics.AUTO_TRANSFER_OUT_HOLD_LIMIT_ACTION_COMPLETED,
            event,
            event.profileId().toString(),
            event.eventId()
        );
        log.info("Published hold limit action completed eventId={} action={} profileId={}", event.eventId(), event.action(), event.profileId());
    }
}
