package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.CloseHoldLimitBreachTaskTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.NoRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import java.time.Duration;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class CloseHoldLimitBreachTaskTaskHandler implements ITaskHandler {

    private final CloseHoldLimitBreachTaskTaskProcessor processor;
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(10);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return processor;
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
        return TaskType.CLOSE_LAUNCHPAD_TASK.name().equals(task.getType());
    }
}


