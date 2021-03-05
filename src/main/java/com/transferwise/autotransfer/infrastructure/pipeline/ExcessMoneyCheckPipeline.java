package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.event.v2.StepEvent;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.tasks.ITasksService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;

import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime;
import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime.RefundFrequency;

@Slf4j
@Component
public class ExcessMoneyCheckPipeline implements AutoTransferPipeline<StepEvent> {

    private static final LocalTime EOD_REFUND_WINDOW_START = LocalTime.of(23, 30); // 11:30 PM at local TZ

    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    private ITasksService tasksService;

    @Autowired
    private FeatureServiceClient featureServiceClient;

    private static final String MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE = "missing_external_account_email_notification_feature";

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
            ExcessMoneyRefundRule triggeredRule = excessMoneyTransfer.getExcessMoney().getTriggeredRule();
            scheduleTransfer(event, triggeredRule.getRefundTime());
        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            // this block is reached if there is excess money but no recipient
            createTaskForMissingExternalAccount(event);
        }
    }

    private void createTaskForMissingExternalAccount(DepositEvent event) {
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

    private void scheduleTransfer(DepositEvent event, RefundTime refundTime) {

        ZonedDateTime scheduledTime = getNextDailyTaskTime(refundTime);

        UUID taskId = UUID.randomUUID();
        log.info("[EXCESS MONEY] Scheduling task {} to {}", taskId, scheduledTime);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(event)
            .setType(TaskType.EXCESS_MONEY_TRANSFER.name())
            .setRunAfterTime(scheduledTime));
    }

    private ZonedDateTime getNextDailyTaskTime(RefundTime refundTime) {

        LocalTime localTimeNow = Instant.now(ClockHolder.getClock()).atZone(refundTime.getRefundTimeZone()).toLocalTime();

        if (refundTime.getRefundFrequency() == RefundFrequency.IMMEDIATE ||
            localTimeNow.compareTo(EOD_REFUND_WINDOW_START) >= 0) {

            return ZonedDateTime.now(ClockHolder.getClock().withZone(refundTime.getRefundTimeZone()));
        }

        ZonedDateTime now = ZonedDateTime.ofInstant(Instant.now(ClockHolder.getClock()), refundTime.getRefundTimeZone());

        return now
            .withHour(EOD_REFUND_WINDOW_START.getHour())
            .withMinute(EOD_REFUND_WINDOW_START.getMinute())
            .withSecond(EOD_REFUND_WINDOW_START.getSecond())
            .withNano(0);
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
