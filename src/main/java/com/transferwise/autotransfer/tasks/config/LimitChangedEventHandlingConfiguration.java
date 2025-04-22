package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.model.HandleExpiredLimitsPayload;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import com.wise.mmruleexecutor.limits.interfaces.model.events.LimitChangedEvent;
import com.wise.mmruleexecutor.limits.interfaces.model.events.LimitChangedType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.UUID;

@Configuration
public class LimitChangedEventHandlingConfiguration {
    private final TaskConfigurationHelper taskConfigurationHelper;

    public LimitChangedEventHandlingConfiguration(TaskConfigurationHelper taskConfigurationHelper) {
        this.taskConfigurationHelper = taskConfigurationHelper;
    }

    @Bean
    public MessageBucket<String, byte[]> limitChangedEventToHandleLimitChangedWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "limitChanged",
            KafkaTopics.LIMIT_CHANGED_EVENT,
            LimitChangedEvent.class,
            this::shouldHandle,
            evt -> WkpTwTaskParams.builder()
                .taskType(TaskType.HANDLE_LIMIT_CHANGED_EVENT.name())
                .uniqueId(UUID.fromString(evt.getEventUuid()))
                .taskPayload(toHandleExpiredLimitsPayload(evt))
                .build()
        );
    }

    private boolean shouldHandle(LimitChangedEvent event) {
        return event.getType() == LimitChangedType.EXPIRED;
    }

    private HandleExpiredLimitsPayload toHandleExpiredLimitsPayload(LimitChangedEvent event) {
        return HandleExpiredLimitsPayload.builder()
            .profileId(event.getProfileId())
            .currency(event.getCurrency())
            .expiredLimitValue(event.getOldLimitValue())
            .expiredLimitCreationTime(event.getOldLimitDateCreated())
            .expiredLimitExpirationTime(event.getChangedDateTime())
            .limitKey(LimitKey.valueOf(event.getLimitKey()))
            .build();
    }
}
