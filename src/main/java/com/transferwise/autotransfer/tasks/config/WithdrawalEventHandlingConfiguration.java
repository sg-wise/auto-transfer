package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.wise.balance.interfaces.event.v2.WithdrawalEvent;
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

    @Bean
    public IKafkaMessageHandler<String> withdrawalEventTaskToMCAActivateTask() {
        return taskConfigurationHelper.buildKafkaToTwTaskHandler(
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            evt -> {
                log.info(evt.toString());
                return balanceLimitService.shouldMcaActivate(evt.getProfileId());
            },
            TaskType.BALANCE_LIMIT_ACTIVATION.name(),
            evt -> UUID.randomUUID());
    }
}
