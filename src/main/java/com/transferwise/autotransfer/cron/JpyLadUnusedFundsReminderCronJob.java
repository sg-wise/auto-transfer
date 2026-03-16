package com.transferwise.autotransfer.cron;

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

    private final JpyLadUnusedFundsTrackingRepository repository;
    private final ITasksService tasksService;
    private final ITransactionsHelper transactionsHelper;
    private final TaskDataSerializer taskDataSerializer;

    public JpyLadUnusedFundsReminderCronJob(
        JpyLadUnusedFundsTrackingRepository repository,
        ITasksService tasksService,
        ITransactionsHelper transactionsHelper,
        TaskDataSerializer taskDataSerializer) {
        this.repository = repository;
        this.tasksService = tasksService;
        this.transactionsHelper = transactionsHelper;
        this.taskDataSerializer = taskDataSerializer;
    }

    @Override
    public ZonedDateTime getNextRunTime() {
        // Run daily at 12pm Japan Time
        return CronExpression.parse("0 0 12 ? * *").next(ZonedDateTime.ofInstant(ClockHolder.getClock().instant(), ZoneId.of("Asia/Tokyo")));
    }

    @Override
    public ProcessResult process(ITask task) {
        Instant now = ClockHolder.getClock().instant();
        Instant thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS);
        Instant sixtyDaysAgo = now.minus(60, ChronoUnit.DAYS);
        Instant ninetyDaysAgo = now.minus(90, ChronoUnit.DAYS);

        // Process first reminders (30+ days in TRACKING_STARTED)
        List<JpyLadUnusedFundsTracking> needingFirstReminder = repository.findTrackingNeedingReminderByState(
            JpyLadUnusedFundsTrackingState.TRACKING_STARTED,
            thirtyDaysAgo
        );
        enqueueReminderTasks(needingFirstReminder);

        // Process second reminders (60+ days in FIRST_REMINDER_SENT)
        List<JpyLadUnusedFundsTracking> needingSecondReminder = repository.findTrackingNeedingReminderByState(
            JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT,
            sixtyDaysAgo
        );
        enqueueReminderTasks(needingSecondReminder);

        // Process third reminders (90+ days in SECOND_REMINDER_SENT)
        List<JpyLadUnusedFundsTracking> needingThirdReminder = repository.findTrackingNeedingReminderByState(
            JpyLadUnusedFundsTrackingState.SECOND_REMINDER_SENT,
            ninetyDaysAgo
        );
        enqueueReminderTasks(needingThirdReminder);

        return new ProcessResult().setResultCode(ProcessResult.ResultCode.SUCCESS);
    }

    @Override
    public ITaskRetryPolicy getFailureRetryPolicy() {
        return new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(1)).setMaxCount(3);
    }

    private void enqueueReminderTasks(List<JpyLadUnusedFundsTracking> trackings) {
        for (JpyLadUnusedFundsTracking tracking : trackings) {
            transactionsHelper.withTransaction().asNew().call(() -> {
                try {
                    enqueueReminderTask(tracking);
                    log.info("[JpyLadUnusedFundsReminderCronJob] Enqueued reminder task for profile {} (tracking id: {}, state: {})",
                        tracking.getProfileId(), tracking.getId(), tracking.getState());
                } catch (Exception e) {
                    log.error("[JpyLadUnusedFundsReminderCronJob] Error enqueueing task for tracking {}: {}", tracking.getId(), e.getMessage());
                    throw new RuntimeException("Error enqueueing reminder task", e);
                }
                return null;
            });
        }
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
