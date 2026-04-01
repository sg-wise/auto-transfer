package com.transferwise.autotransfer.cron;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.model.JpyLadUnusedFundsReminderCommand;
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking;
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState;
import com.transferwise.autotransfer.persistence.repository.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRepository;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.baseutils.transactionsmanagement.ITransactionsHelper;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.TaskDataSerializer;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.transferwise.tasks.impl.jobs.interfaces.IJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
public class JpyLadUnusedFundsReminderCronJob implements IJob {

    private static final int FIRST_REMINDER_DAYS = 30;
    private static final int SECOND_REMINDER_DAYS = 60;
    private static final int THIRD_REMINDER_DAYS = 90;

    private static final int TEST_FIRST_REMINDER_MINUTES = 10;
    private static final int TEST_SECOND_REMINDER_MINUTES = 20;
    private static final int TEST_THIRD_REMINDER_MINUTES = 30;

    private static final String TEST_CRON_SCHEDULE_FEATURE_FLAG = "jpy-lad-test-cron-schedule-enabled";
    private static final String TEST_REMINDER_INTERVALS_FEATURE_FLAG = "jpy-lad-test-intervals-enabled";

    private final JpyLadUnusedFundsTrackingRepository repository;
    private final ITasksService tasksService;
    private final ITransactionsHelper transactionsHelper;
    private final TaskDataSerializer taskDataSerializer;
    private final Features features;

    public JpyLadUnusedFundsReminderCronJob(
        JpyLadUnusedFundsTrackingRepository repository,
        ITasksService tasksService,
        ITransactionsHelper transactionsHelper,
        TaskDataSerializer taskDataSerializer,
        Features features) {
        this.repository = repository;
        this.tasksService = tasksService;
        this.transactionsHelper = transactionsHelper;
        this.taskDataSerializer = taskDataSerializer;
        this.features = features;
    }

    @Override
    public ZonedDateTime getNextRunTime() {
        if (isTestCronScheduleEnabled()) {
            // Run every 5 minutes in test mode
            return ZonedDateTime.now(ZoneId.of("Asia/Tokyo")).plusMinutes(5);
        }

        // Run daily at 12pm Japan Time
        return CronExpression.parse("0 0 12 ? * *").next(ZonedDateTime.ofInstant(ClockHolder.getClock().instant(), ZoneId.of("Asia/Tokyo")));
    }

    @Override
    public ProcessResult process(ITask task) {
        Instant now = ClockHolder.getClock().instant();

        // Query with most aggressive thresholds (test mode) to capture all candidates
        Instant tenMinutesAgo = now.minus(TEST_FIRST_REMINDER_MINUTES, ChronoUnit.MINUTES);
        Instant twentyMinutesAgo = now.minus(TEST_SECOND_REMINDER_MINUTES, ChronoUnit.MINUTES);
        Instant thirtyMinutesAgo = now.minus(TEST_THIRD_REMINDER_MINUTES, ChronoUnit.MINUTES);

        // Process first reminders
        List<JpyLadUnusedFundsTracking> firstReminderCandidates = repository.findTrackingNeedingReminderByState(
            JpyLadUnusedFundsTrackingState.TRACKING_STARTED,
            tenMinutesAgo
        );
        processReminderCandidates(firstReminderCandidates, now, TEST_FIRST_REMINDER_MINUTES, FIRST_REMINDER_DAYS);

        // Process second reminders
        List<JpyLadUnusedFundsTracking> secondReminderCandidates = repository.findTrackingNeedingReminderByState(
            JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT,
            twentyMinutesAgo
        );
        processReminderCandidates(secondReminderCandidates, now, TEST_SECOND_REMINDER_MINUTES, SECOND_REMINDER_DAYS);

        // Process third reminders
        List<JpyLadUnusedFundsTracking> thirdReminderCandidates = repository.findTrackingNeedingReminderByState(
            JpyLadUnusedFundsTrackingState.SECOND_REMINDER_SENT,
            thirtyMinutesAgo
        );
        processReminderCandidates(thirdReminderCandidates, now, TEST_THIRD_REMINDER_MINUTES, THIRD_REMINDER_DAYS);

        return new ProcessResult().setResultCode(ProcessResult.ResultCode.SUCCESS);
    }

    private void processReminderCandidates(List<JpyLadUnusedFundsTracking> candidates, Instant now,
                                           int testMinutes, int prodDays) {
        for (JpyLadUnusedFundsTracking tracking : candidates) {
            boolean isTestProfile = features.isEnabledForProfile(
                TEST_REMINDER_INTERVALS_FEATURE_FLAG,
                tracking.getProfileId()
            );

            Instant applicableThreshold = isTestProfile
                ? now.minus(testMinutes, ChronoUnit.MINUTES)
                : now.minus(prodDays, ChronoUnit.DAYS);

            // Only enqueue if tracking started at or before the applicable threshold
            if (!tracking.getStartedAt().isAfter(applicableThreshold)) {
                transactionsHelper.withTransaction().asNew().call(() -> {
                    try {
                        enqueueReminderTask(tracking);
                        log.info("[JpyLadUnusedFundsReminderCronJob] Enqueued reminder task for profile {} (tracking id: {}, state: {}, isTestProfile: {})",
                            tracking.getProfileId(), tracking.getId(), tracking.getState(), isTestProfile);
                    } catch (Exception e) {
                        log.error("[JpyLadUnusedFundsReminderCronJob] Error enqueueing task for tracking {}: {}", tracking.getId(), e.getMessage());
                        throw new RuntimeException("Error enqueueing reminder task", e);
                    }
                    return null;
                });
            }
        }
    }

    private boolean isTestCronScheduleEnabled() {
        return features.isEnabled(TEST_CRON_SCHEDULE_FEATURE_FLAG);
    }

    @Override
    public ITaskRetryPolicy getFailureRetryPolicy() {
        return new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(1)).setMaxCount(3);
    }

    private void enqueueReminderTask(JpyLadUnusedFundsTracking tracking) {
        JpyLadUnusedFundsReminderCommand command = new JpyLadUnusedFundsReminderCommand(tracking.getProfileId());

        String uniqueKey = String.format("jpy-lad-reminder-%d-%s-%s",
            tracking.getProfileId(),
            tracking.getStartedAt().toString(),
            tracking.getState().name()
        );

        tasksService.addTask(new ITasksService.AddTaskRequest()
            .setType(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name())
            .setTaskId(UUID.nameUUIDFromBytes(uniqueKey.getBytes(StandardCharsets.UTF_8)))
            .setData(taskDataSerializer.serializeToJson(command)));
    }
}
