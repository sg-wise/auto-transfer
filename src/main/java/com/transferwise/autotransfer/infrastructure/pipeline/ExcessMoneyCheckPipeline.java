package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.ExcessMoneyTransferEvent;
import com.transferwise.autotransfer.model.MissingExcessMoneyRecipientNotificationEvent;
import com.transferwise.autotransfer.model.RecurringExcessMoneyEvent;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.event.v2.StepEvent;
import ee.tw.rate.core.SimpleRateClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime;
import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime.RefundFrequency;
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService.CUMULATIVE_AGGREGATION_PARTNERS;

@Slf4j
@Component
public class ExcessMoneyCheckPipeline implements AutoTransferPipeline<StepEvent> {

    private static final LocalTime EOD_REFUND_WINDOW_START = LocalTime.of(23, 30); // 11:30 PM at local TZ

    @Autowired
    protected ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    protected ExcessMoneyConditionService excessMoneyConditionService;

    @Autowired
    protected ITasksService tasksService;

    @Autowired
    protected FeatureServiceClient featureServiceClient;

    @Autowired
    protected SimpleRateClient rateClient;

    @Autowired
    protected JapanVerificationServiceClientV2 japanVerificationClient;

    @Autowired
    protected ITaskDataSerializer taskDataSerializer;

    private static final String MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE = "missing_external_account_email_notification_feature";

    @Override
    public void process(StepEvent event, UUID taskId, long processingTriesCount, Long actorId) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, taskId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    private void processDepositEvent(DepositEvent event, UUID taskId) {
            log.info("[EXCESS MONEY] Starting task {}", taskId);
            List<ExcessMoneyTransfer> excessMoneyTransfers = excessMoneyTransferService.getExcessMoneyTransferList(event.getProfileId(), event.getTarget().getAmount().getCurrency());
            if (excessMoneyTransfers.isEmpty()) {
                log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", event.getProfileId());
                return;
            }
            if (excessMoneyTransfers.size() > 1) {
                log.info("[EXCESS MONEY] Multiple excess money transfers required for deposit event {} from profile {}", event.getStepId(), event.getProfileId());
            }

            ExcessMoneyRefundRule triggeredRule = excessMoneyTransfers.stream().findFirst().get().getExcessMoney().getTriggeredRule();
            if (triggeredRule.getRefundTime().getRefundFrequency() == RefundFrequency.POST_BUFFER_PERIOD) {
                scheduleRecurringExcessMoneyCheck(event);
                return;
            }

            excessMoneyTransfers.forEach(emt -> {
                try {
                    event.setProfileId(emt.getExcessMoney().getProfile().getId());
                    if (emt.getRecipientId() == null) {
                        // this block is reached if there is excess money but no recipient
                        log.info("[EXCESS MONEY] Missing excess money recipient for profile {}", emt.getExcessMoney().getProfile().getId());
                        if (isMissingExternalAccountTaskRequired(emt.getExcessMoney())) {
                            if (isDummyEmailPartnerProfile(emt.getExcessMoney().getProfile())) {
                                log.warn("[EXCESS MONEY] Missing excess money recipient for partner profile {} with dummy email", emt.getExcessMoney().getProfile().getId());
                                return;
                            }
                            createTaskForMissingExternalAccount(event, emt.getExcessMoney().getProfile().getId());
                        }
                    } else {
                        scheduleTransfer(event, emt.getExcessMoney().getProfile().getId(), triggeredRule.getRefundTime());
                    }
                } catch (Exception e) {
                    log.info("[EXCESS MONEY] Unable to retrieve Excess Money Transfer for profile {}", emt.getExcessMoney().getProfile().getId());
                }
            });
    };

    private boolean isDummyEmailPartnerProfile(Profile profile) {
        return (profile.getCreatorClientId() != null && CUMULATIVE_AGGREGATION_PARTNERS.contains(profile.getCreatorClientId()));
    }

    private boolean isMissingExternalAccountTaskRequired(ExcessMoney excessMoney) {
        return excessMoney.getTriggeredRule().getHoldLimitBreachedNotificationTemplate() != null;
    }

    private void createTaskForMissingExternalAccount(DepositEvent event, Long excessMoneyProfileId) {
        if (featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
            event.getProfileId())) {
            ZonedDateTime scheduledTime = getMissingExternalAccountNotificationScheduledTime();
            UUID taskId = UUID.randomUUID();
            log.info("[EXCESS MONEY]  Missing external account notification task {}", taskId);
            MissingExcessMoneyRecipientNotificationEvent data = new MissingExcessMoneyRecipientNotificationEvent(event.getProfileId(), excessMoneyProfileId, event.getTarget().getAmount().getCurrency());
            tasksService.addTask(new ITasksService
                .AddTaskRequest()
                .setTaskId(taskId)
                .setData(taskDataSerializer.serializeToJson(data))
                .setRunAfterTime(scheduledTime)
                .setType(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name()));
        }
    }

    private void scheduleRecurringExcessMoneyCheck(DepositEvent event) {
        if (shouldStartNewRecurringExcessCheckChain(event)) {
            ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
            UUID newRecurringExcessMoneyCheckTaskId = UUID.randomUUID();
            RecurringExcessMoneyEvent data = new RecurringExcessMoneyEvent(event.getProfileId(), event.getTarget().getAmount().getCurrency(), event.getCreationTime());
            log.info("[EXCESS MONEY] Scheduling task {} with id {} at {} for profile {}", TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), newRecurringExcessMoneyCheckTaskId, now, event.getProfileId());
            tasksService.addTask(new ITasksService
                    .AddTaskRequest()
                    .setTaskId(newRecurringExcessMoneyCheckTaskId)
                    .setData(taskDataSerializer.serializeToJson(data))
                    .setType(TaskType.RECURRING_EXCESS_MONEY_CHECK.name())
                    .setRunAfterTime(now));
            BalanceLimitExcess result = japanVerificationClient.startBalanceLimitExcessForProfile(event.getProfileId(), newRecurringExcessMoneyCheckTaskId.toString(), Optional.of(event.getCreationTime().atZone(ZoneOffset.UTC))).block();
            if (result != null) {
                log.info("Started BalanceLimitExcess {} for profile {} at {}", result.getId(), event.getProfileId(), result.getExcessStartedAt());
            }
         } else {
            log.info("[EXCESS MONEY] Not scheduling {} task for profile {} as there's already an ongoing check", TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), event.getProfileId());
        }
    }

    private void scheduleTransfer(DepositEvent event, Long excessMoneyProfileId, RefundTime refundTime) {

        ZonedDateTime scheduledTime = getNextTaskRuntime(refundTime);
        ExcessMoneyTransferEvent data = new ExcessMoneyTransferEvent(event.getProfileId(), excessMoneyProfileId, event.getTarget().getAmount().getCurrency());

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

    private ZonedDateTime getMissingExternalAccountNotificationScheduledTime() {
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

    private boolean shouldStartNewRecurringExcessCheckChain(DepositEvent depositEvent) {
        // if it doesn't exist, we can start a new one.
        BalanceLimitExcess existingRecord = japanVerificationClient.getActiveBalanceLimitExcessForProfile(depositEvent.getProfileId()).block();
        if (existingRecord != null) {
            log.info("Found active balance limit excess record with ID {} for profile {}", existingRecord.getId(), depositEvent.getProfileId());
        }
        return existingRecord == null;
    }
}
