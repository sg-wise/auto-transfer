package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.IndiaInPersonKycDeferredTopupSetupTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import lombok.RequiredArgsConstructor;

import java.time.Duration;

@RequiredArgsConstructor
public class IndiaInPersonKycDeferredTopupSetupTaskHandler implements ITaskHandler {

    private final IndiaInPersonKycDeferredTopupSetupTaskProcessor processor;
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(2);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy()
        .setMaxProcessingDuration(Duration.ofMinutes(5));

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return processor;
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return new ExponentialTaskRetryPolicy()
            .setDelay(Duration.ofSeconds(60))
            .setMultiplier(2)
            .setMaxCount(3)
            .setMaxDelay(Duration.ofMinutes(5));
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
        return TaskType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP_SETUP.name().equals(task.getType());
    }
}
