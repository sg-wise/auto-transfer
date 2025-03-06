package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.receiveonly.tasks.HandleExpiredLimitsTaskProcessor;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class HandleExpiredLimitsTaskHandler implements ITaskHandler {

    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(2);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));
    private final ITaskRetryPolicy retryPolicy = new ExponentialTaskRetryPolicy()
        .setDelay(Duration.ofMinutes(1))
        .setMultiplier(2)
        .setMaxCount(5)
        .setMaxDelay(Duration.ofMinutes(5));

    private final HandleExpiredLimitsTaskProcessor handleExpiredLimitsTaskProcessor;

    public HandleExpiredLimitsTaskHandler(HandleExpiredLimitsTaskProcessor handleExpiredLimitsTaskProcessor) {
        this.handleExpiredLimitsTaskProcessor = handleExpiredLimitsTaskProcessor;
    }

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return handleExpiredLimitsTaskProcessor;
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
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return retryPolicy;
    }

    @Override
    public boolean handles(IBaseTask task) {
        return TaskType.HANDLE_LIMIT_CHANGED_EVENT.name().equals(task.getType());
    }
}
