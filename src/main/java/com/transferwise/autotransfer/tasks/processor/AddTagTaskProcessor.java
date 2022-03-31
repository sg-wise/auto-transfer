package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.NoRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.*;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.Value;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

import static lombok.AccessLevel.PRIVATE;

/**
 * Calls Ninjas to add tag on transfer.
 * We made it a task because Ninjas sees transfers on a read-only replica.
 * If that lags, the Ninjas endpoint call fails and we need to be able to retry it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class AddTagTaskProcessor implements ISyncTaskProcessor, ITaskHandler {

    @Value
    public static class Payload {
        Long transferId;
        String tagName;
    }

    JsonConverter jsonConverter;
    ITasksService tasksService;
    ITaskDataSerializer taskDataSerializer;
    NinjasClient ninjasClient;

    ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(4);
    ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofSeconds(30));

    public void trigger(Long transferId, String tagName) {
        var data = new Payload(transferId, tagName);
        tasksService.addTask(new ITasksService
                .AddTaskRequest()
                .setTaskId(UUID.randomUUID())
                .setData(taskDataSerializer.serializeToJson(data))
                .setSubType(transferId.toString() + "," + tagName) // so we know which entry fails on task error
                .setType(TaskType.ADD_TAG.name()));
    }

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return this;
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return new NoRetryPolicy();
    }

    @Override
    public ITaskConcurrencyPolicy getConcurrencyPolicy(IBaseTask task) {
        return concurrencyPolicy;
    }

    @Override
    public ITaskProcessingPolicy getProcessingPolicy(IBaseTask task) {
        return processingPolicy;
    }

    @Override
    public boolean handles(IBaseTask task) {
        return TaskType.ADD_TAG.name().equals(task.getType());
    }

    @SneakyThrows
    @Override
    public ProcessResult process(ITask task) {
        var data = jsonConverter.toObject(task.getData(), Payload.class);

        log.info("[DDEXP-1957] Add tag {} to transfer {}", data.tagName, data.transferId);
        ninjasClient.addTransferTag(data.transferId, data.tagName);

        return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
