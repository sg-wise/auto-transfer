package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.ExcessMoneyTransferEvent;
import com.transferwise.autotransfer.model.MissingExcessMoneyRecipientNotificationEvent;
import com.transferwise.autotransfer.model.RecurringExcessMoneyEvent;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import ee.tw.rate.core.SimpleRateClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime;
import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime.RefundFrequency;
import static com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney.CUMULATIVE_AGGREGATION_PARTNERS;

@Slf4j
@Component
public class ExcessMoneyCheckPipeline {

    private static final LocalTime EOD_REFUND_WINDOW_START = LocalTime.of(23, 30); // 11:30 PM at local TZ

    @Autowired
    protected ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    protected GetExcessMoney getExcessMoney;

    @Autowired
    protected ITasksService tasksService;

    @Autowired
    protected Features features;

    @Autowired
    protected SimpleRateClient rateClient;

    @Autowired
    protected JapanVerificationServiceClientV2 japanVerificationClient;

    @Autowired
    protected ITaskDataSerializer taskDataSerializer;

    private static final String MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE = "missing_external_account_email_notification_feature";

    public void process(Long profileId, SiteCurrency currency, Instant eventTime, UUID taskId, Boolean shouldDeactivateImmediately) {
        log.info("[EXCESS MONEY] Starting task {}", taskId);
        Optional<ExcessMoneyTransfer> maybeExcessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(profileId, currency);
        if (maybeExcessMoneyTransfer.isEmpty()) {
            log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", profileId);
            return;
        }

        ExcessMoneyRefundRule triggeredRule = maybeExcessMoneyTransfer.get().getExcessMoney().getTriggeredRule();
        if (triggeredRule.getRefundTime().getRefundFrequency() == RefundFrequency.POST_BUFFER_PERIOD) {
            scheduleRecurringExcessMoneyCheck(profileId, currency, eventTime);
            return;
        }

        ExcessMoneyTransfer excessMoneyTransfer = maybeExcessMoneyTransfer.get();
        Profile profile = excessMoneyTransfer.getExcessMoney().getProfile();

        try {
            if (excessMoneyTransfer.getRecipientId() == null) {
                // this block is reached if there is excess money but no recipient
                log.info("[EXCESS MONEY] Missing excess money recipient for profile {}", profile.getId());
                if (isMissingExternalAccountTaskRequired(excessMoneyTransfer.getExcessMoney())) {
                    if (isDummyEmailPartnerProfile(profile)) {
                        log.warn("[EXCESS MONEY] Missing excess money recipient for partner profile {} with dummy email", profile.getId());
                        return;
                    }
                    createTaskForMissingExternalAccount(profileId, currency, profile.getId(), shouldDeactivateImmediately);
                }
            } else {
                scheduleTransfer(profileId, currency, profile.getId(), triggeredRule.getRefundTime());
            }
        } catch (Exception e) {
            log.info("[EXCESS MONEY] Unable to retrieve Excess Money Transfer for profile {}", profile.getId());
        }

    }

    private boolean isDummyEmailPartnerProfile(Profile profile) {
        return (profile.getCreatorClientId() != null && CUMULATIVE_AGGREGATION_PARTNERS.contains(profile.getCreatorClientId()));
    }

    private boolean isMissingExternalAccountTaskRequired(ExcessMoney excessMoney) {
        return excessMoney.getTriggeredRule().getHoldLimitBreachedNotificationTemplate() != null;
    }

    private void createTaskForMissingExternalAccount(Long profileId, SiteCurrency currency, Long excessMoneyProfileId, Boolean shouldDeactivateImmediately) {
        UUID taskId = UUID.randomUUID();

        log.info("[EXCESS MONEY]  Missing external account notification task {}", taskId);

        MissingExcessMoneyRecipientNotificationEvent data = new MissingExcessMoneyRecipientNotificationEvent(
            profileId,
            excessMoneyProfileId,
            currency,
            shouldDeactivateImmediately);

        ITasksService.AddTaskRequest addTaskRequest = new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name());

        tasksService.addTask(addTaskRequest);
    }

    private void scheduleRecurringExcessMoneyCheck(Long profileId, SiteCurrency currency, Instant eventTime) {
        if (shouldStartNewRecurringExcessCheckChain(profileId)) {
            UUID newRecurringExcessMoneyCheckTaskId = UUID.randomUUID();
            BalanceLimitExcess result = japanVerificationClient.startBalanceLimitExcessForProfile(profileId, newRecurringExcessMoneyCheckTaskId.toString(), Optional.of(eventTime.atZone(ZoneOffset.UTC))).block();

            if (result == null || result.getId() == null) {
                log.error("[EXCESS MONEY] Failed to start balance limit excess for profile {}", profileId);
                throw new RuntimeException("Failed to start balance limit excess for profile " + profileId);
            }

            log.info("Started BalanceLimitExcess {} for profile {} at {}", result.getId(), profileId, result.getExcessStartedAt());
            RecurringExcessMoneyEvent data = new RecurringExcessMoneyEvent(profileId, currency, eventTime, result.getId());

            ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
            log.info("[EXCESS MONEY] Scheduling task {} with id {} at {} for profile {}", TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), newRecurringExcessMoneyCheckTaskId, now, profileId);
            tasksService.addTask(new ITasksService
                .AddTaskRequest()
                .setTaskId(newRecurringExcessMoneyCheckTaskId)
                .setData(taskDataSerializer.serializeToJson(data))
                .setType(TaskType.RECURRING_EXCESS_MONEY_CHECK.name())
                .setRunAfterTime(now));
        } else {
            log.info("[EXCESS MONEY] Not scheduling {} task for profile {} as there's already an ongoing check", TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), profileId);
        }
    }

    private void scheduleTransfer(Long profileId, SiteCurrency currency, Long excessMoneyProfileId, RefundTime refundTime) {

        ZonedDateTime scheduledTime = getNextTaskRuntime(refundTime);
        ExcessMoneyTransferEvent data = new ExcessMoneyTransferEvent(profileId, excessMoneyProfileId, currency);

        UUID taskId = UUID.randomUUID();
        log.info("[EXCESS MONEY] Scheduling task {} to {}", taskId, scheduledTime);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.EXCESS_MONEY_TRANSFER.name())
            .setRunAfterTime(scheduledTime));
    }

    private ZonedDateTime getNextTaskRuntime(RefundTime refundTime) {

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock().withZone(refundTime.getRefundTimeZone()));
        LocalTime localTimeNow = now.toLocalTime();

        if (refundTime.getRefundFrequency() == RefundFrequency.IMMEDIATE ||
            localTimeNow.compareTo(EOD_REFUND_WINDOW_START) >= 0) {
            return now;
        }

        return now
            .withHour(EOD_REFUND_WINDOW_START.getHour())
            .withMinute(EOD_REFUND_WINDOW_START.getMinute())
            .withSecond(EOD_REFUND_WINDOW_START.getSecond())
            .withNano(0);
    }

    private boolean shouldStartNewRecurringExcessCheckChain(Long profileId) {
        // if it doesn't exist, we can start a new one.
        BalanceLimitExcess existingRecord = japanVerificationClient.getActiveBalanceLimitExcessForProfile(profileId).block();
        if (existingRecord != null) {
            log.info("Found active balance limit excess record with ID {} for profile {}", existingRecord.getId(), profileId);
        }
        return existingRecord == null;
    }
}
