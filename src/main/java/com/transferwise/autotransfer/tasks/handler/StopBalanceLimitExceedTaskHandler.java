package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.infrastructure.service.StopBalanceLimitExceed;
import com.transferwise.autotransfer.model.StopBalanceLimitExceedCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.NoRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
public class StopBalanceLimitExceedTaskHandler implements ITaskHandler {
    private final StopBalanceLimitExceed stopBalanceLimitExceed;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(2);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));
    private final ITaskRetryPolicy retryPolicy = new NoRetryPolicy();

    public StopBalanceLimitExceedTaskHandler(StopBalanceLimitExceed stopBalanceLimitExceed) {
        this.stopBalanceLimitExceed = stopBalanceLimitExceed;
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
    public ITaskProcessor getProcessor(IBaseTask task) {
        return (ISyncTaskProcessor) iTask -> {
            Task typedTask = (Task) iTask;
            StopBalanceLimitExceedCommand event = jsonConverter.toObject(typedTask.getData(), StopBalanceLimitExceedCommand.class);
            boolean shouldStop = stopBalanceLimitExceed.shouldStop(event.profileId());
            log.info("[StopBalanceLimitExceedTaskHandler] balance limit exceed for {} should be stopped: {}", event.profileId(), shouldStop);
            if (shouldStop) stopBalanceLimitExceed.execute(event.profileId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        };
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return retryPolicy;
    }

    @Override
    public boolean handles(IBaseTask task) {
        return TaskType.STOP_BALANCE_LIMIT_EXCEED.name().equals(task.getType());
    }
}
