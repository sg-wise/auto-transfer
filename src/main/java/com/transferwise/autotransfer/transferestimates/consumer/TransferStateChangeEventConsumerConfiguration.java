package com.transferwise.autotransfer.transferestimates.consumer;

import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.processor.TransferStateChangeEventProcessorFactory;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class TransferStateChangeEventConsumerConfiguration {
    private final TaskConfigurationHelper taskConfigurationHelper;
    private final TransferStateChangeEventProcessorFactory transferStateChangeEventProcessorFactory;

    @Bean
    public IKafkaMessageHandler<String> transferStateChangeForHandlingEstimates() {
        return taskConfigurationHelper.buildKafkaToMultipleTwTaskHandler(
            KafkaTopics.TRANSFER_STATE_CHANGE,
            TransferStateChangeEvent.class,
            fetchTasksToBeCreatedIfHandlerIsPresent(),
            (evt, taskName) -> UUID.nameUUIDFromBytes((taskName + "-" + evt.getTransferId()).getBytes()));
    }

    private Function<TransferStateChangeEvent, Set<TaskType>> fetchTasksToBeCreatedIfHandlerIsPresent() {
        return transferStateChangeEventProcessorFactory::checkTransferStateChangeEventHandlersAndGetTasksToBeCreated;
    }
}
