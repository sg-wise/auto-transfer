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
        // We send a reminder on day 0
        // We account restrict when we retry the task 2 days later, if necessary
        ArrayList<Long> customRetriesDays = new ArrayList<>(List.of(2L));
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
