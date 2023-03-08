package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.CustomTaskRetryPolicy;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor;
import com.transferwise.common.context.TwContextClockHolder;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.*;
import lombok.RequiredArgsConstructor;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
public class MissingExcessMoneyRecipientNotificationTaskHandler implements ITaskHandler {

    private final MissingExcessMoneyRecipientNotificationTaskProcessor processor;
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));
    private final static ZoneId DEFAULT_SINGAPORE_TIME_ZONE = ZoneId.of("Asia/Singapore");

    // Note that this is in UTC Datetime
    private final static Instant FINAL_DATETIME_SWITCH_OVER_FOR_OLD_RETRY_POLICY = Instant.parse("2023-03-09T07:00:00Z");

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return processor;
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        // Note that the value is with reference from the current day that this function is executed NOT from the start
        // of when the task was first executed
        Task baseTask = (Task) task;

        // UTC time
        ZonedDateTime dateTimeForLastCustomProcessingForOldRetryPolicy = ZonedDateTime.ofInstant(FINAL_DATETIME_SWITCH_OVER_FOR_OLD_RETRY_POLICY, DEFAULT_SINGAPORE_TIME_ZONE);

        ZonedDateTime now = TwContextClockHolder.getClock().instant().atZone(DEFAULT_SINGAPORE_TIME_ZONE);

        // Specifically to handle for profiles who are already have tasks scheduled for them. This should align their
        // 3rd attempt to be in line with other users on the intended flow
        if (baseTask.getProcessingTriesCount() == 2 && dateTimeForLastCustomProcessingForOldRetryPolicy.compareTo(now) > 0) {
            return new CustomTaskRetryPolicy(
                new ArrayList<>(List.of(1L, 5L, 1L))
            );
        }

        return new CustomTaskRetryPolicy(
            new ArrayList<>(List.of(3L, 3L, 1L))
        );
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
        return TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name().equals(task.getType());
    }

}
