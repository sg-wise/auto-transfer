package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.DepositIssueTaskProcessor;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;

public class DepositIssueTaskHandler implements ITaskHandler {

    @Autowired
    DepositIssueTaskProcessor processor;

    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(2);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

    @Override
    public ITaskProcessor getProcessor() {
        return processor;
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy() {
        return new ExponentialTaskRetryPolicy()
                .setDelay(Duration.ofSeconds(60))
                .setMultiplier(2)
                .setMaxCount(5)
                .setMaxDelay(Duration.ofMinutes(5));
    }

    @Override
    public ITaskConcurrencyPolicy getConcurrencyPolicy() {
        return concurrencyPolicy;
    }

    @Override
    public ITaskProcessingPolicy getProcessingPolicy() {
        return processingPolicy;
    }

    @Override
    public boolean handles(String type) {
        return TaskType.DEPOSIT_ISSUE.name().equals(type);
    }
}
