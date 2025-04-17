package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.model.jpydefaultholdinglimitnotif.StartJpyLimitTrackingActivityCommand;
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity;
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.baseutils.transactionsmanagement.ITransactionsHelper;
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
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Component
public class StartJpyLimitTrackingActivityTaskHandler implements ITaskHandler {
  private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(2);
  private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));
  private final ITaskRetryPolicy retryPolicy = new NoRetryPolicy();
  private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
  private final JpyDefaultHoldingLimitTrackingActivityRepository repository;
  private final ITransactionsHelper transactionsHelper;

  public StartJpyLimitTrackingActivityTaskHandler(JpyDefaultHoldingLimitTrackingActivityRepository repository, ITransactionsHelper transactionsHelper) {
    this.repository = repository;
    this.transactionsHelper = transactionsHelper;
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
      StartJpyLimitTrackingActivityCommand command = jsonConverter.toObject(typedTask.getData(), StartJpyLimitTrackingActivityCommand.class);
      Optional<JpyDefaultHoldingLimitTrackingActivity> maybeLatestActivity = getLatestActivityByProfile(command.profileId());

      if (maybeLatestActivity.isPresent()) {
        JpyDefaultHoldingLimitTrackingActivity latestActivity = maybeLatestActivity.get();
        Instant latestActivityTimeStamp = latestActivity.getStoppedAt() != null ? latestActivity.getStoppedAt() : latestActivity.getStartedAt();

        if (latestActivityTimeStamp.isAfter(command.startDatetime())) {
          log.info("[StartJpyLimitTrackingActivityTaskHandler] Not starting JPY limit activity tracking for profileId: {} because an existing activity is already started or stopped at: {}", command.profileId(), latestActivityTimeStamp);
          return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }
      }

      // Check if there is already a non-stopped activity for this profile
      Optional<JpyDefaultHoldingLimitTrackingActivity> maybeActivity = getLatestNonStoppedActivity(command.profileId())
        .map(activity -> {
          activity.setStoppedAt(command.startDatetime());
          activity.setStopReason(JpyDefaultHoldingLimitTrackingActivity.stopReason.NEW_EVENT_OCCURRED.name());
          return activity;
        });

      JpyDefaultHoldingLimitTrackingActivity jpyDefaultHoldingLimitTrackingActivity = JpyDefaultHoldingLimitTrackingActivity
        .builder()
        .userProfileId(command.profileId())
        .startedAt(command.startDatetime())
        .startedByTransactionId(command.transactionId())
        .startedByStepId(command.stepId())
        .build();
      log.info("[StartJpyLimitTrackingActivityTaskHandler] Starting JPY limit activity tracking for profileId: {}", command.profileId());

      // Save the new activity and stop the previous one if it exists
      transactionsHelper.withTransaction().asNew().call(
        () -> {
          maybeActivity.ifPresent(repository::save);
          repository.save(jpyDefaultHoldingLimitTrackingActivity);
          return null;
        }
      );
      return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    };
  }

  @Override
  public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
    return retryPolicy;
  }

  @Override
  public boolean handles(IBaseTask task) {
    return TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name().equals(task.getType());
  }

  private Optional<JpyDefaultHoldingLimitTrackingActivity> getLatestActivityByProfile(Long profileId) {
    return repository.findLatestStartedOrStoppedActivity(profileId);
  }

  private Optional<JpyDefaultHoldingLimitTrackingActivity> getLatestNonStoppedActivity(Long profileId) {
    return Optional.ofNullable(repository.findLatestNotStoppedActivity(profileId));
  }
}
