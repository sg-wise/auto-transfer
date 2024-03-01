package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class TransferStateChangeEventConsumerConfiguration {
    private final TaskConfigurationHelper taskConfigurationHelper;
    private final List<ITransferStateChangeEventProcessor> transferStateChangeEventProcessors;

    @Bean
    public IKafkaMessageHandler<String> transferStateChangeForHandlingEstimates() {
        return taskConfigurationHelper.buildKafkaToMultipleTwTaskHandler(
            KafkaTopics.TRANSFER_STATE_CHANGE,
            TransferStateChangeEvent.class,
            fetchTasksToBeCreatedIfHandlerIsPresent(),
            (evt, taskName) -> UUID.nameUUIDFromBytes((taskName + "-" + evt.getTransferId()).getBytes()));
    }

    private Function<TransferStateChangeEvent, Set<TaskType>> fetchTasksToBeCreatedIfHandlerIsPresent() {
        return (transferStateChangeEvent) -> transferStateChangeEventProcessors.stream()
            .filter(processor -> processor.handlesTransferStateChangeEvent(transferStateChangeEvent))
            .map(processor -> processor.getTaskType(transferStateChangeEvent))
            .collect(Collectors.toSet());
    }
}
