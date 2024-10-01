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

@Data
@Builder
public class WkpTwTaskParams<M> {
    private String taskType; // mandatory
    private UUID uniqueId; // mandatory
    private M taskPayload; // mandatory
    private String taskSubType; // optional
    private Duration delayInMs; // optional

    public static final String WKP_SUB_TYPE = "wkp";
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    public ITasksService.AddTaskRequest buildTwTaskAddRequest() {
        var request = new ITasksService.AddTaskRequest();
        validateParams();
        request.setTaskId(uniqueId);
        request.setType(taskType);
        request.setSubType(taskSubType != null ? WKP_SUB_TYPE + taskSubType : WKP_SUB_TYPE);
        request.setData(jsonConverter.fromObjectToBytes(taskPayload));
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
        if (this.uniqueId == null) {
            throw new IllegalArgumentException("Unique id is required");
        }
        if (this.taskPayload == null) {
            throw new IllegalArgumentException("Task payload is required");
        }
    }
}
