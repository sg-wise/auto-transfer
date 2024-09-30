package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.ITasksService;
import lombok.Builder;
import lombok.Data;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.function.Function;

@Data
@Builder
public class WkpTwTaskParams<M> {
    private String taskType; // mandatory
    private Function<M, UUID> uniqueIdProvider; // mandatory
    private Function<M, Object> twTaskDataTransformer; // optional
    private String taskSubType; // optional
    private Duration delayInMs; // optional

    public static final String WKP_SUB_TYPE = "wkp";
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    public ITasksService.AddTaskRequest buildTwTaskAddRequest(M event) {
        var request = new ITasksService.AddTaskRequest();
        validateParams();
        request.setTaskId(uniqueIdProvider.apply(event));
        request.setType(taskType);
        request.setSubType(taskSubType != null ? WKP_SUB_TYPE + taskSubType : WKP_SUB_TYPE);
        request.setData(jsonConverter.fromObjectToBytes(twTaskDataTransformer != null ? twTaskDataTransformer.apply(event) : event));
        if (delayInMs != null) {
            request.setRunAfterTime(ZonedDateTime.now(ClockHolder.getClock())
                .plus(delayInMs.toMillis(), ChronoUnit.MILLIS));
        }
        return request;
    }

    private void validateParams() {
        if (this.taskType == null) {
            throw new IllegalArgumentException("Task type is required");
        }
        if (this.uniqueIdProvider == null) {
            throw new IllegalArgumentException("Unique id provider is required");
        }
    }
}
