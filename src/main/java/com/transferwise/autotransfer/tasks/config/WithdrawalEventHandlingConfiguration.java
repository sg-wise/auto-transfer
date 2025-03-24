package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.StopBalanceLimitExceed;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.model.StopBalanceLimitExceedCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.wise.balance.interfaces.event.v2.WithdrawalEvent;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class WithdrawalEventHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final BalanceLimitService balanceLimitService;
    private final StopBalanceLimitExceed stopBalanceLimitExceed;

    @Bean
    public MessageBucket<String, byte[]> withdrawalEventTaskToMCAActivateWkpTaskMessageHandler(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToMcaActivate",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            evt -> balanceLimitService.shouldMcaActivate(evt.getProfileId()),
            this::withdrawalEventToMcaTaskParamProvider
        );
    }

    private WkpTwTaskParams<Object> withdrawalEventToMcaTaskParamProvider(WithdrawalEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.BALANCE_LIMIT_ACTIVATION.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdrawal-to-mca-activate-" + event.getStepId()).getBytes()))
            .taskPayload(new BalanceLimitActivationCommand(event.getProfileId()))
            .build();
    }

    @Bean
    MessageBucket<String, byte[]> withdrawalEventTaskToStopBalanceLimitExcessCheckTaskMessageHandler(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToStopBalanceLimitExcess",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            evt -> {
                log.info("[WithdrawalEventHandlingConfiguration] withdrawal event received - step id {} txn id {} profile id {}", evt.getStepId(), evt.getTransactionId(), evt.getProfileId());
                return stopBalanceLimitExceed.shouldStop(evt.getProfileId());
            },
            this::withdrawalEventToStopBalanceLimitExcessParamProvider
        );
    }

    private WkpTwTaskParams<Object> withdrawalEventToStopBalanceLimitExcessParamProvider(WithdrawalEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.STOP_BALANCE_LIMIT_EXCEED.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdrawal-to-stop-balance-limit-exceed" + event.getStepId()).getBytes()))
            .taskPayload(new StopBalanceLimitExceedCommand(event.getProfileId()))
            .build();
    }
}
