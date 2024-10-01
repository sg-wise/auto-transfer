package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.consumers.WithdrawalEventConsumer;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import com.wise.balance.interfaces.event.v2.WithdrawalEvent;
import java.util.UUID;

import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class WithdrawalEventHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final BalanceLimitService balanceLimitService;

    @Bean
    public IKafkaMessageHandler<String> withdrawalEventTaskToMCAActivateTaskMessageHandler() {
        return taskConfigurationHelper.buildKafkaToTwTaskHandler(
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            evt -> {
                boolean willHandle = balanceLimitService.shouldMcaActivate(evt.getProfileId());
                if(willHandle) {
                    log.info("[withdrawalEventTaskToMCAActivateTaskMessageHandler] handling withdrawal event with step id {} for profile {}",
                        evt.getStepId(), evt.getProfileId());
                }
                return willHandle;
            },
            TaskType.BALANCE_LIMIT_ACTIVATION.name(),
            evt -> UUID.randomUUID());
    }

    @Bean
    public MessageBucket<String, byte[]> withdrawalEventTaskToMCAActivateWkpTaskMessageHandler(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToMcaActivate",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            this::withdrawalEventToMcaActivateIdProvider,
            evt -> balanceLimitService.shouldMcaActivate(evt.getProfileId()),
            this::withdrawalEventToMcaTaskParamProvider
        );
    }

    @Bean
    public KafkaMessageToTaskConverter<?> withdrawalEventTaskToMCAActivateTask() {
        return new WithdrawalEventConsumer(balanceLimitService).getMessageToTaskConverter();
    }

    private UUID withdrawalEventToMcaActivateIdProvider(WithdrawalEvent event) {
        return UUID.nameUUIDFromBytes(("withdrawal-to-mca-activate-" + event.getStepId()).getBytes());
    }

    private BalanceLimitActivationCommand getBalanceLimitActivationCommandFromWithdrawalEvent(WithdrawalEvent event) {
        return new BalanceLimitActivationCommand(event.getProfileId());
    }

    private WkpTwTaskParams<Object> withdrawalEventToMcaTaskParamProvider(WithdrawalEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.BALANCE_LIMIT_ACTIVATION.name())
            .uniqueId(withdrawalEventToMcaActivateIdProvider(event))
            .taskPayload(getBalanceLimitActivationCommandFromWithdrawalEvent(event))
            .build();
    }
}
