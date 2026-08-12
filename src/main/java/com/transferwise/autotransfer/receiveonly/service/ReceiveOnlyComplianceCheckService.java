package com.transferwise.autotransfer.receiveonly.service;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositProcessor;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.response.AccountResponse;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;
import lombok.Data;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class ReceiveOnlyComplianceCheckService {

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;

    private final NotificationService notificationService;
    private final ISystemOptionService systemOptionService;
    @Qualifier("receiveOnlyDepositRefundProcessor")
    private final ReceiveOnlyDepositProcessor refundBackToSender;
    private final ITasksService tasksService;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    public static final Duration SCHEDULED_TASK_RUN_AFTER = Duration.ofMinutes(1);
    private static final Duration SCHEDULED_MICRO_DEPOSIT_COMPLIANCE_TASK_RUN_AFTER = Duration.ofDays(3);
    private static final String SLACK_MESSAGE = "Receive only profile with profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d> "
        + "has non-zero balances, trigger=%s cc: %s to check if it's due to blacklisted recipient or unsupported recipient IFSC or microdeposit";
    private static final String SLACK_MESSAGE_AMOUNT_LIMIT = "Receive only profile with profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d> "
        + "has an incoming deposit greater or smaller than the allowed limits. Proceeding to refund to sender";
    private static final String SLACK_GROUP_INR_PAYOPS_ONCALL = "<!subteam^S0BMNNNMU0L>";

    private static final Map<SiteCurrency, BigDecimal> MICRODEPOSIT_THRESHOLD = Map.of(
        SiteCurrency.AUD, new BigDecimal(1),
        SiteCurrency.CAD, new BigDecimal(1),
        SiteCurrency.EUR, new BigDecimal(1),
        SiteCurrency.GBP, new BigDecimal(1),
        SiteCurrency.USD, new BigDecimal(1),
        SiteCurrency.NZD, new BigDecimal(1),
        SiteCurrency.HUF, new BigDecimal(270),
        SiteCurrency.SGD, new BigDecimal(1)
    );
    // NOTE: This depends on the scheduled task. Currently, we run the compliance check on T and the first retry (retry count = 1) on T+12 hours delay
    // and then every 24 hours afterward. Since we want the notifications to go out after day 4, we're setting the threshold to 4
    private static final int NON_EMPTY_BALANCE_RETRY_COUNT_TO_SEND_NOTIF = 4;

    public CheckResult runComplianceCheck(@NonNull Long profileId, String trigger, Long retryCount) {
        AccountResponse accountResponse = getAccountResponse(profileId);
        if (allBalancesAreNonPositive(accountResponse)) {
            return new CheckResult(true);
        }

        if (hasNonMicrodepositBalance(accountResponse) || retryCount >= NON_EMPTY_BALANCE_RETRY_COUNT_TO_SEND_NOTIF) {
            sendNonEmptyBalancesAlert(profileId, trigger);
        }

        return new CheckResult(false);
    }

    @Transactional(rollbackFor = Exception.class)
    public CheckResult checkAndExecuteMicroDepositRefund(UUID taskUUID, DepositEvent depositEvent, String trigger) {
        AccountResponse accountResponse = getAccountResponse(depositEvent.getProfileId());

        if (balanceForCurrencyIsNonPositive(accountResponse, depositEvent.getSource().getAmount().getCurrency())) {
            return new CheckResult(true);
        }

        refundBackToSender.execute(depositEvent, taskUUID, ReceiveOnlyDepositProcessor.ProcessingEventType.INVALID_DEPOSIT_AMOUNT);
        // To ensure that the refund task was actually successful
        addReceiveOnlyComplianceCheckTask(depositEvent.getProfileId(), trigger, taskUUID, Duration.ofDays(1));
        return new CheckResult(true);
    }

    @Transactional(rollbackFor = Exception.class)
    public void addReceiveOnlyComplianceCheckTask(@NonNull Long profileId, String trigger, UUID idempotenceId, Duration runAfterDuration) {
        if (!systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK, false)) {
            log.info("Receive only compliance check disabled using system-option ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK");
            return;
        }

        ITasksService.AddTaskResponse addTaskResponse = tasksService.addTask(new ITasksService.AddTaskRequest()
            .setTaskId(UUID.randomUUID())
            .setType(TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name())
            .setSubType(trigger)
            .setUniqueKey("compliance-monitoring-" + trigger + idempotenceId)
            .setData(jsonConverter.fromObjectToBytes(profileId))
            .setRunAfterTime(ZonedDateTime.now(ClockHolder.getClock()).plus(runAfterDuration))
        );

        log.info("Added task to run compliance check for receive only profile with profileId={}, taskId={} and trigger={}", profileId,
            addTaskResponse.getTaskId(), trigger);
    }

    @Transactional(rollbackFor = Exception.class)
    public void addReceiveOnlyMicroDepositComplianceCheckTask(@NonNull DepositEvent depositEvent, String trigger, UUID idempotenceId) {
        if (!systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK, false)) {
            log.info("Receive only compliance micro deposit check disabled using system-option ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK");
            return;
        }

        ITasksService.AddTaskResponse addTaskResponse = tasksService.addTask(new ITasksService.AddTaskRequest()
            .setTaskId(UUID.randomUUID())
            .setType(TaskType.RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK.name())
            .setSubType(trigger)
            .setUniqueKey("micro-deposit-compliance-monitoring-" + trigger + idempotenceId)
            .setData(jsonConverter.fromObjectToBytes(depositEvent))
            .setRunAfterTime(ZonedDateTime.now(ClockHolder.getClock()).plus(SCHEDULED_MICRO_DEPOSIT_COMPLIANCE_TASK_RUN_AFTER))
        );

        log.info("Added task to run micro deposit compliance check for receive only profile with profileId={}, taskId={} and trigger={}",
            depositEvent.getProfileId(), addTaskResponse.getTaskId(), trigger);
    }

    private AccountResponse getAccountResponse(Long profileId) {
        return balanceClient.getActiveAccount(profileId)
            .orElseThrow(() -> new IllegalArgumentException("Unable to get balance account for profileId=" + profileId));
    }

    private boolean allBalancesAreNonPositive(AccountResponse accountResponse) {
        return accountResponse.getBalances().stream().map(BalanceWithBankDetailsValue::getAmount).map(MoneyValue::getValue)
            .allMatch(value -> BigDecimal.ZERO.compareTo(value) >= 0);
    }

    private boolean balanceForCurrencyIsNonPositive(AccountResponse accountResponse, SiteCurrency currency) {
        return accountResponse.getBalances().stream()
            .filter(balance -> balance.getCurrency() == currency)
            .map(BalanceWithBankDetailsValue::getAmount)
            .map(MoneyValue::getValue)
            .allMatch(value -> BigDecimal.ZERO.compareTo(value) >= 0);
    }

    private boolean hasNonMicrodepositBalance(AccountResponse accountResponse) {
        return accountResponse.getBalances().stream()
            .map(BalanceWithBankDetailsValue::getAmount)
            .anyMatch(moneyValue -> {
                if (MICRODEPOSIT_THRESHOLD.containsKey(moneyValue.getCurrency())) {
                    return moneyValue.getValue().compareTo(MICRODEPOSIT_THRESHOLD.get(moneyValue.getCurrency())) > 0;
                }
                log.error("Unsupported currency for checking microdeposits={}, profileId={}",
                    moneyValue.getCurrency(),
                    accountResponse.getProfileId()
                );
                return true;
            });
    }

    private void sendNonEmptyBalancesAlert(Long profileId, String trigger) {
        var message = String.format(SLACK_MESSAGE, profileId, profileId, trigger, SLACK_GROUP_INR_PAYOPS_ONCALL);
        notificationService.notify(Notification.builder()
            .username("Compliance Check")
            .channel("#receive-only-monitoring")
            .text(message)
            .build());
    }

    public void notifyForInvalidAmount(DepositEvent depositEvent) {
        var message = String.format(SLACK_MESSAGE_AMOUNT_LIMIT, depositEvent.getProfileId(), depositEvent.getProfileId());
        notificationService.notify(Notification.builder()
            .username("Compliance Check")
            .channel("#receive-only-monitoring")
            .text(message)
            .build());
    }

    @Data
    public static class CheckResult {

        private final boolean isCheckSuccessful;
    }
}
