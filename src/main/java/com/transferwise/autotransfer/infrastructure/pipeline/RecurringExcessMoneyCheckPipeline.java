package com.transferwise.autotransfer.infrastructure.pipeline;

import com.google.common.collect.ImmutableMap;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.ExcessMoneyTransferEvent;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.tasks.PipelineTaskScheduledRetryException;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.handler.RecurringExcessMoneyCheckTaskHandler;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.vo.MoneyValue;
import ee.tw.rate.core.SimpleRateClient;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
public class RecurringExcessMoneyCheckPipeline {
    @Autowired
    protected ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    protected NotificationService notificationService;

    @Autowired
    protected INotificationServiceClient notificationServiceClient;

    @Autowired
    @Qualifier("cached")
    protected ProfileClient profileClient;

    @Autowired
    protected ITasksService tasksService;

    @Autowired
    protected SimpleRateClient rateClient;

    @Autowired
    protected JapanVerificationServiceClientV2 japanVerificationClient;

    @Autowired
    private ITaskDataSerializer taskDataSerializer;

    @Autowired
    private BalanceLimitService balanceLimitService;

    public void process(Long profileId, SiteCurrency depositTargetCurrency, Instant depositCreationTime, UUID taskId, long processingTriesCount, Long balanceLimitExcessId) {
        Optional<ExcessMoneyTransfer> maybeExcessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositTargetCurrency);

        // This is necessary for backwards compatibility with existing RecurringExcessMoneyEvent w/o balanceLimitExcessId
        // If balanceLimitExcess has been stopped async, we can stop this task from running already
        if (balanceLimitExcessId != null) {
            Optional<BalanceLimitExcess> maybeBalanceLimitExcess = japanVerificationClient.getBalanceLimitExcess(profileId, balanceLimitExcessId).blockOptional();
            if (maybeBalanceLimitExcess.isPresent() && !maybeBalanceLimitExcess.get().isActive()) {
                log.info("[RECURRING EXCESS MONEY CHECK] Balance limit excess {} is no longer active, stopping excess money check for profile {}", balanceLimitExcessId, profileId);
                return;
            }
        }

        // The moment there's no excess money - this task is done & balance limit excess is marked as stopped
        if (maybeExcessMoneyTransfer.isEmpty()) {
            log.info("[RECURRING EXCESS MONEY CHECK] Stopping balance limit excess {} for profile {}", balanceLimitExcessId, profileId);
            japanVerificationClient.stopBalanceLimitExcessesForProfile(profileId).block();
            return;
        }

        ExcessMoneyTransfer excessMoneyTransfer = maybeExcessMoneyTransfer.get();
        processExcessMoney(profileId, depositTargetCurrency, depositCreationTime, taskId, excessMoneyTransfer.getExcessMoney(), excessMoneyTransfer.getRecipientId() != null);
    }

    public void processExcessMoney(Long profileId, SiteCurrency depositTargetCurrency, Instant depositCreationTime, UUID taskId, ExcessMoney excessMoney, boolean hasExternalAccountSetup) {
        ExcessMoneyRefundRule rule = excessMoney.getTriggeredRule();

        if (isBufferPeriodOver(rule, depositCreationTime)) {
            if (hasExternalAccountSetup) {
                scheduleImmediateTransfer(profileId, depositTargetCurrency, rule);
            } else {
                balanceLimitService.performDeactivationIfEligible(excessMoney, false);
            }

            japanVerificationClient.stopBalanceLimitExcessesForProfile(profileId).block();
        } else {
            ZonedDateTime deadline = depositCreationTime.plus(rule.getRefundTime().getBufferPeriod()).atZone(rule.getRefundTime().getRefundTimeZone());
            if (isNotificationNeeded(rule, depositCreationTime)) {
                notifyCustomer(profileId, excessMoney, deadline, hasExternalAccountSetup);
            }
            throw new PipelineTaskScheduledRetryException("[RECURRING EXCESS MONEY CHECK] Profile " + profileId + " has until " + deadline + " to withdraw excess, hasExternalAccount=" + hasExternalAccountSetup + ". Scheduling retry..");
        }
    }

    private void scheduleImmediateTransfer(Long profileId, SiteCurrency depositCurrency, ExcessMoneyRefundRule rule) {
        ZonedDateTime scheduledTime = ZonedDateTime.now(ClockHolder.getClock());
        UUID taskId = UUID.randomUUID();

        Profile profile = profileClient.getProfileById(profileId);
        try {
            ExcessMoneyTransferEvent data = new ExcessMoneyTransferEvent(profileId, profileId, depositCurrency);
            tasksService.addTask(new ITasksService
                .AddTaskRequest()
                .setTaskId(taskId)
                .setData(taskDataSerializer.serializeToJson(data))
                .setType(TaskType.EXCESS_MONEY_TRANSFER.name())
                .setRunAfterTime(scheduledTime));
        } catch (Exception exception) {
            log.error("[RECURRING EXCESS MONEY CHECK] Failed to schedule refund transfer for profile {} with exception {} ",
                profileId,
                exception.getMessage());
            notifyRefundFailureSlack(profileId, new MoneyValue(rule.getLimitAmount(profile), rule.getLimitCurrency()));
            throw exception; // so that the task is retried
        }
    }

    private void notifyCustomer(Long profileId, ExcessMoney excessMoney, ZonedDateTime deadline, boolean hasExternalAccountSetup) {
        ExcessMoneyRefundRule triggeredRule = excessMoney.getTriggeredRule();
        MoneyValue excessAmount = excessMoney.getExcessAmount();
        MoneyValue excessAmountInLimitCurrency = new MoneyValue(excessAmount.getValue().multiply(getRate(excessAmount.getCurrency(), triggeredRule.getLimitCurrency())), triggeredRule.getLimitCurrency());
        Duration lastNotificationOffset = triggeredRule.getExcessMoneyNotificationIntervals().get(triggeredRule.getExcessMoneyNotificationIntervals().size() - 1);
        long daysToDeadlineFromLastNotification = triggeredRule.getRefundTime().getBufferPeriod().minus(lastNotificationOffset).toDays();
        DateTimeFormatter formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
        try {
            Profile profile = profileClient.getProfileById(profileId);

            ImmutableMap<String, Object> payload = ImmutableMap.<String, Object>builder()
                .put("excessAmount", Map.of(
                    "amount", formatExcessAmountForEmail(excessAmountInLimitCurrency.getValue()),
                    "currency", excessAmountInLimitCurrency.getCurrency().getCode()
                ))
                .put("country", triggeredRule.getProfileCountry().countryISO2code())
                .put("reminderDays", daysToDeadlineFromLastNotification)
                .put("allowanceAmount", Map.of(
                    "amount", triggeredRule.getLimitAmount(profile),
                    "currency", triggeredRule.getLimitCurrency().getCode()
                ))
                .put("externalAccountSetup", hasExternalAccountSetup)
                .put("expiryDate", formatter.format(deadline))
                .build();

            log.info("[RECURRING EXCESS MONEY CHECK] - Sending notification for profile {} " +
                "with payload {}", profile.getId(), payload);

            CreateMessageCommand command = CreateMessageCommand.builder()
                .notificationId(triggeredRule.getExcessMoneyNotificationId())
                .userId(profile.getUserId())
                .id(UUID.randomUUID().toString())
                .profileId(profile.getId())
                .payload(payload)
                .build();

            notificationServiceClient.sendNotification(command);
            log.info("[RECURRING EXCESS MONEY CHECK] - Notification sent for profile {} " +
                "with payload {}", profile.getId(), command.getPayload());
        } catch (Exception exception) {
            log.error("[RECURRING EXCESS MONEY CHECK] Failed to send notification for profile {} with exception {} ",
                profileId,
                exception.getMessage());
            notifyEmailFailureSlack(profileId, excessMoney.getExcessAmount(), deadline);
            throw exception; // so that the task is retried
        }
    }

    private boolean isNotificationNeeded(ExcessMoneyRefundRule rule, Instant depositCreationTime) {
        return StringUtils.isNotEmpty(rule.getExcessMoneyNotificationId()) && inNotificationWindow(depositCreationTime, rule);
    }

    private boolean inNotificationWindow(Instant depositCreationTime, ExcessMoneyRefundRule rule) {
        if (rule.getExcessMoneyNotificationIntervals() == null || rule.getExcessMoneyNotificationIntervals().isEmpty()) {
            return false;
        }
        Instant now = Instant.now(ClockHolder.getClock());
        Instant taskNextScheduledAt = now.plus(Duration.ofHours(RecurringExcessMoneyCheckTaskHandler.SCHEDULED_RETRY_DELAY_HOURS));
        return rule.getExcessMoneyNotificationIntervals().stream().anyMatch(i ->
            depositCreationTime.plus(i).isAfter(now)
                && !depositCreationTime.plus(i).isAfter(taskNextScheduledAt));

    }

    private void notifyRefundFailureSlack(Long profileId, MoneyValue excess) {
        String slackMessage = String.format(
            "Failed to schedule refund transfer for profile %d. Profile has excess of %s%s that needs to be transferred immediately",
            profileId,
            formatExcessAmountForSlack(excess.getValue()),
            excess.getCurrency().getCode()
        );
        notificationService.notify(slackMessage);
    }

    private void notifyEmailFailureSlack(Long profileId, MoneyValue excess, ZonedDateTime deadline) {
        String slackMessage = String.format(
            "Failed to send balance over threshold notification for profile %d. Profile has excess of %s%s which needs to be reduced by %s",
            profileId,
            formatExcessAmountForSlack(excess.getValue()),
            excess.getCurrency().getCode(),
            deadline
        );
        notificationService.notify(slackMessage);
    }

    private BigDecimal getRate(SiteCurrency fromCcy, SiteCurrency toCcy) {
        try {
            return BigDecimal.valueOf(rateClient.getRate(fromCcy, toCcy).getValue());
        } catch (Exception ex) {
            throw new RuntimeException("Error fetching rate", ex);
        }
    }

    private BigDecimal formatExcessAmountForEmail(BigDecimal value) {
        return value.setScale(0, RoundingMode.UP);
    }

    private BigDecimal formatExcessAmountForSlack(BigDecimal value) {
        return value.setScale(2, RoundingMode.UP);
    }

    private boolean isBufferPeriodOver(ExcessMoneyRefundRule rule, Instant depositCreationTime) {
        return Duration.between(depositCreationTime, Instant.now(ClockHolder.getClock())).compareTo(rule.getRefundTime().getBufferPeriod()) >= 0;
    }
}
