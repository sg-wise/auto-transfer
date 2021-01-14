package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.event.v2.StepEvent;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.tasks.ITasksService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.*;
import java.util.UUID;

@Slf4j
@Component
public class ExcessMoneyCheckPipeline implements AutoTransferPipeline<StepEvent> {
    private static final LocalTime transferStartTime = LocalTime.of(15, 30); // UTC time, 11:30pm Singapore time
    private static final LocalTime transferEndTime = LocalTime.of(16, 0);   // UTC time, Midnight Singapore time
    private static Clock clock = Clock.systemUTC();

    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    private ITasksService tasksService;


    @Autowired
    FeatureServiceClient featureServiceClient;

    private static final String MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE
            = "missing_external_account_email_notification_feature";

    @Override
    public void process(StepEvent event, UUID transferId, long processingTriesCount) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, transferId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID uniqueTransferId) {
        try {
            log.info("[EXCESS MONEY] Starting task {}", uniqueTransferId);
            ExcessMoneyTransfer excessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(event);
            if (excessMoneyTransfer == null) {
                log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", event.getProfileId());
                return;
            }
            scheduleTransfer(event);
        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException){
            // this block is reached if there is excess money but no recipient
            createTaskForMissingExternalAccount(event);
        }
    }

    private void createTaskForMissingExternalAccount(DepositEvent event){
        if (featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                event.getProfileId())) {
            ZonedDateTime scheduledTime = getMissingExternalAccountNotficationScheduledTime();
            UUID taskId = UUID.randomUUID();
            log.info("[EXCESS MONEY]  Missing external account notification task {}", taskId);
            tasksService.addTask(new ITasksService
                    .AddTaskRequest()
                    .setTaskId(taskId)
                    .setData(event)
                    .setRunAfterTime(scheduledTime)
                    .setType(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name()));
        }
    }

    private void scheduleTransfer(DepositEvent event) {
        ZonedDateTime scheduledTime = shouldRunNow()
                ? ZonedDateTime.ofInstant(Instant.now(), ZoneOffset.UTC)
                : getNextDailyTaskTime();
        UUID taskId = UUID.randomUUID();
        log.info("[EXCESS MONEY] Scheduling task {} to {}", taskId, scheduledTime);
        tasksService.addTask(new ITasksService
                .AddTaskRequest()
                .setTaskId(taskId)
                .setData(event)
                .setType(TaskType.EXCESS_MONEY_TRANSFER.name())
                .setRunAfterTime(scheduledTime));
    }

    private boolean shouldRunNow() {
        ZonedDateTime now = ZonedDateTime.ofInstant(Instant.now(clock), ZoneOffset.UTC);
        LocalTime timeNow = now.toLocalTime();
        return (timeNow.compareTo(transferStartTime) >= 0 && timeNow.compareTo(transferEndTime) <= 0);
    }

    private ZonedDateTime getNextDailyTaskTime() {
        ZonedDateTime now = ZonedDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
        ZonedDateTime dailyTaskTime = now
                .withHour(transferStartTime.getHour())
                .withMinute(transferStartTime.getMinute())
                .withSecond(transferStartTime.getSecond())
                .withNano(0);
        if (dailyTaskTime.compareTo(now) < 0) {
            dailyTaskTime = dailyTaskTime.plusDays(1);
        }
        return dailyTaskTime;
    }

    private ZonedDateTime getMissingExternalAccountNotficationScheduledTime() {
        ZonedDateTime now = ZonedDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
        // 2 PM Singapore Time
        ZonedDateTime taskTime = now
                .withHour(6)
                .withMinute(0)
                .withSecond(0)
                .withNano(0);
        if (taskTime.compareTo(now) < 0) {
            taskTime = taskTime.plusDays(1);
        }
        return taskTime;
    }
}
