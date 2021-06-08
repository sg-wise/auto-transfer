package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.event.v2.StepEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.tasks.ITasksService;
import ee.tw.rate.api.SimpleRateClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime;
import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime.RefundFrequency;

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

    private static final String MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE = "missing_external_account_email_notification_feature";

    @Override
    public void process(StepEvent event, UUID taskId, long processingTriesCount) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, taskId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID taskId) {
        try {
            log.info("[EXCESS MONEY] Starting task {}", taskId);
            ExcessMoneyTransfer excessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(event);
            if (excessMoneyTransfer == null) {
                log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", event.getProfileId());
                return;
            }
            ExcessMoneyRefundRule triggeredRule = excessMoneyTransfer.getExcessMoney().getTriggeredRule();
            if (triggeredRule.getRefundTime().getRefundFrequency() == RefundFrequency.POST_BUFFER_PERIOD) {
                scheduleRecurringExcessMoneyCheck(event, triggeredRule);
            } else {
                scheduleTransfer(event, triggeredRule.getRefundTime());
            }
        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            // this block is reached if there is excess money but no recipient
            log.info("[EXCESS MONEY] Missing excess money recipient for profile {}", event.getProfileId());
            if (isMissingExternalAccountTaskRequired(missingExcessMoneyRecipientException.getExcessMoney())) {
                createTaskForMissingExternalAccount(event);
            }
            ExcessMoneyRefundRule triggeredRule = missingExcessMoneyRecipientException.getExcessMoney().getTriggeredRule();
            if (triggeredRule.getRefundTime().getRefundFrequency() == RefundFrequency.POST_BUFFER_PERIOD) {
                scheduleRecurringExcessMoneyCheck(event, triggeredRule);
            }
        }
    }

    private boolean isMissingExternalAccountTaskRequired(ExcessMoney excessMoney) {
        return excessMoney.getTriggeredRule().getMissingExcessRecipientNotificationId() != null;
    }

    private void createTaskForMissingExternalAccount(DepositEvent event) {
        if (featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
            event.getProfileId())) {
            ZonedDateTime scheduledTime = getMissingExternalAccountNotificationScheduledTime();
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

    public void scheduleRecurringExcessMoneyCheck(DepositEvent event, ExcessMoneyRefundRule refundRule) {
        if (shouldStartNewRecurringExcessCheckChain(event, refundRule.getLimitAmount(), refundRule.getLimitCurrency())) {
            ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
            UUID newRecurringExcessMoneyCheckTaskId = UUID.randomUUID();
            log.info("[EXCESS MONEY] Scheduling task {} with id {} at {} for profile {}", TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), newRecurringExcessMoneyCheckTaskId, now, event.getProfileId());
            tasksService.addTask(new ITasksService
                    .AddTaskRequest()
                    .setTaskId(newRecurringExcessMoneyCheckTaskId)
                    .setData(event)
                    .setType(TaskType.RECURRING_EXCESS_MONEY_CHECK.name())
                    .setRunAfterTime(now));
            BalanceLimitExcess result = japanVerificationClient.startBalanceLimitExcessForProfile(event.getProfileId(), newRecurringExcessMoneyCheckTaskId.toString(), Optional.of(event.getCreationTime().atZone(ZoneOffset.UTC))).block();
            if (result != null) {
                log.info("Started BalanceLimitExcess {} for profile {} at {}", result.getId(), event.getProfileId(), result.getExcessStartedAt());
            }
         } else {
            log.info("[EXCESS MONEY] Not scheduling {} task for profile {} as balance was already over threshold before deposit event", TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), event.getProfileId());
        }
    }

    private void scheduleTransfer(DepositEvent event, RefundTime refundTime) {

        ZonedDateTime scheduledTime = getNextTaskRuntime(refundTime);

        UUID taskId = UUID.randomUUID();
        log.info("[EXCESS MONEY] Scheduling task {} to {}", taskId, scheduledTime);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(event)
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

    private boolean shouldStartNewRecurringExcessCheckChain(DepositEvent depositEvent, BigDecimal threshold, SiteCurrency thresholdCurrency) {
        boolean inferredResult = !wasBalanceOverThresholdBeforeDeposit(depositEvent, threshold, thresholdCurrency);
        // if it doesn't exist, we can start a new one.
        boolean persistedResult = japanVerificationClient.getActiveBalanceLimitExcessForProfile(depositEvent.getProfileId()).block() == null;

        // shadow-mode for persistedResult.
        if (inferredResult != persistedResult) {
            log.warn("Inconsistency in recurring-excess decision trigger for profile " + depositEvent.getProfileId() + ". inferredResult " + inferredResult + " persistedResult " + persistedResult + ".");
        }

        return inferredResult; // stick with inferred result for now.
    }

    // If the balance is already above the threshold, the assumption is that a previous deposit event would've triggered all the necessary tasks.
    // This doesn't handle the case where market movements pushed the account above the threshold prior to this event.
    private boolean wasBalanceOverThresholdBeforeDeposit(DepositEvent depositEvent, BigDecimal threshold, SiteCurrency thresholdCurrency) {
        Long profileId = depositEvent.getProfileId();
        MoneyValue depositAmount = depositEvent.getTarget().getAmount();
        Optional<MoneyValue> currentBalanceOptional = excessMoneyConditionService.getTotalBalance(profileId, thresholdCurrency);
        if (!currentBalanceOptional.isPresent()) {
            log.error("[EXCESS MONEY] Could not obtain current balance for profile={}", profileId);
            return false;
        }
        BigDecimal depositInThresholdCurrency = depositAmount.getValue().multiply(getRate(depositAmount.getCurrency(), thresholdCurrency));
        MoneyValue currentBalance = currentBalanceOptional.get();
        log.info("[EXCESS MONEY] Total balance for profile {} before recent deposit = {}{}", depositEvent.getProfileId(), currentBalance.getValue().subtract(depositInThresholdCurrency), thresholdCurrency.getCode());
        return (currentBalance.getValue().subtract(depositInThresholdCurrency)).compareTo(threshold) > 0;
    }

    private BigDecimal getRate(SiteCurrency fromCcy, SiteCurrency toCcy) {
        try {
            return BigDecimal.valueOf(rateClient.getRate(fromCcy, toCcy).getValue());
        } catch (Exception ex) {
            throw new RuntimeException("Error fetching rate", ex);
        }
    }
}
