package com.transferwise.autotransfer.tasks;

import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.apache.kafka.clients.consumer.ConsumerRecord;

public abstract class KafkaToTaskConsumer<T>  {
    public KafkaMessageToTaskConverter getMessageToTaskConverter() {
        return new KafkaMessageToTaskConverter<>(
            this.getMessageType(),
            this::filterAndTransform,
            new IKafkaMessageHandler.Topic().setAddress(this.getChannelName())
        );
    }

    public abstract String getChannelName();

    public abstract Class<T> getMessageType();

    public abstract boolean filterAndTransform(
        T event,
        ConsumerRecord<String, String> record,
        ITasksService.AddTaskRequest taskRequest
    );

    public abstract boolean isPreconditionSatisfied(T event);
}
