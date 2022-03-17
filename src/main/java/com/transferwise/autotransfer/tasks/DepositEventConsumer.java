package com.transferwise.autotransfer.tasks;

import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.tasks.ITasksService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Slf4j
@AllArgsConstructor
public class DepositEventConsumer extends KafkaToTaskConsumer<DepositEvent> {

    private final DepositEventTaskIdentifier depositEventTaskIdentifier;

    @Override
    public String getTopicName() {
        return KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC;
    }

    @Override
    public Class<DepositEvent> getMessageType() {
        return DepositEvent.class;
    }

    @Override
    public boolean filterAndTransform(DepositEvent event, ConsumerRecord<String, String> record,
                                      ITasksService.AddTaskRequest taskRequest) {
        TaskType taskType = depositEventTaskIdentifier.getTaskType(event);
        if (taskType == TaskType.NONE) {
            return false;
        }

        log.info("Transforming deposit event to deposit tasks");
        taskRequest.setData(record.value().getBytes(StandardCharsets.UTF_8)) // TODO: Move to use kafka to tw-task consumer
                .setTaskId(UUID.randomUUID()) // We will use same UUID for transfer Id idempotence.
                .setType(taskType.name())
                .setSubType(""); // TODO: Add country specific subtype to give more flexibility to retry by country
        // TODO: Add more context to the tasks to make retry on the same context eg: transferId
        return true;
    }

    @Override
    public boolean isPreconditionSatisfied(DepositEvent event) {
        return depositEventTaskIdentifier.getTaskType(event) != TaskType.NONE;
    }
}
