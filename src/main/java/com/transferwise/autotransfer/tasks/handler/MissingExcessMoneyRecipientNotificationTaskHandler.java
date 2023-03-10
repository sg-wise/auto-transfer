package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.CustomTaskRetryPolicy;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.*;
import lombok.RequiredArgsConstructor;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
public class MissingExcessMoneyRecipientNotificationTaskHandler implements ITaskHandler {

    private final MissingExcessMoneyRecipientNotificationTaskProcessor processor;
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return processor;
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        // Note that the value is with reference from the current day that this function is executed NOT from the start
        // of when the task was first executed
        ArrayList<Long> customRetriesDays = new ArrayList<>(List.of(3L, 3L, 1L));
        return new CustomTaskRetryPolicy(customRetriesDays);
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
