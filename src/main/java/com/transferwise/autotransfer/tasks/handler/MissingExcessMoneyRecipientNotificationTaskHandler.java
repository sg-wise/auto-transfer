package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.*;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;

@RequiredArgsConstructor
@AllArgsConstructor
@Slf4j
public class MissingExcessMoneyRecipientNotificationTaskHandler implements ITaskHandler {

    @Autowired
    public MissingExcessMoneyRecipientNotificationTaskProcessor processor;
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) { return processor; }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return new ExponentialTaskRetryPolicy()
                .setDelay(Duration.ofDays(1))
                .setMaxCount(3);
    }

    @Override
    public ITaskConcurrencyPolicy getConcurrencyPolicy(IBaseTask task) { return concurrencyPolicy; }

    @Override
    public ITaskProcessingPolicy getProcessingPolicy(IBaseTask task) { return processingPolicy; }

    @Override
    public boolean handles(IBaseTask task) { return TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name().equals(task.getType()); }

}
