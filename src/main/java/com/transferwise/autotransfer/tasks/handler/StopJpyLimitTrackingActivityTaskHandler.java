package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.model.jpydefaultholdinglimitnotif.StopJpyLimitTrackingActivityCommand;
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity;
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository;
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
import java.util.Optional;

@Slf4j
@Component
public class StopJpyLimitTrackingActivityTaskHandler implements ITaskHandler {
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(2);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));
    private final ITaskRetryPolicy retryPolicy = new NoRetryPolicy();
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final JpyDefaultHoldingLimitTrackingActivityRepository repository;

    public StopJpyLimitTrackingActivityTaskHandler(JpyDefaultHoldingLimitTrackingActivityRepository repository) {
        this.repository = repository;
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
            StopJpyLimitTrackingActivityCommand command = jsonConverter.toObject(typedTask.getData(), StopJpyLimitTrackingActivityCommand.class);

            // Check for an active activity for this profile
            Optional<JpyDefaultHoldingLimitTrackingActivity> maybeActivity = getLatestNonStoppedActivity(command.profileId());
            if (maybeActivity.isEmpty()) {
                log.warn("[StopJpyLimitTrackingActivityTaskHandler] profile: {} does not have an active activity", command.profileId());
                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            }

            JpyDefaultHoldingLimitTrackingActivity activity = maybeActivity.get();

            if (activity.getStartedAt().isAfter(command.endDatetime())) {
                log.warn("[StopJpyLimitTrackingActivityTaskHandler] profile: {} activity started at {} is after the command's datetime {}", command.profileId(), activity.getStartedAt(), command.endDatetime());
                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            }

            // We have already checked if profile is below balance when task was being created
            activity.setStoppedAt(command.endDatetime());
            activity.setStopReason(JpyDefaultHoldingLimitTrackingActivity.stopReason.BALANCE_UNDER_LIMIT.name());
            repository.save(activity);
            
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        };
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return retryPolicy;
    }

    @Override
    public boolean handles(IBaseTask task) {
        return TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name().equals(task.getType());
    }

    private Optional<JpyDefaultHoldingLimitTrackingActivity> getLatestNonStoppedActivity(Long profileId) {
        return Optional.ofNullable(repository.findLatestNotStoppedActivity(profileId));
    }
}
