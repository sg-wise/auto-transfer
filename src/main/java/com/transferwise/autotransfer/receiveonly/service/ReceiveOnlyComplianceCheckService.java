package com.transferwise.autotransfer.receiveonly.service;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.mapper.JsonConverter;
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
import java.util.Optional;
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
	private final ITasksService tasksService;
	private final JsonConverter jsonConverter;

	private static final Duration SCHEDULED_TASK_RUN_AFTER = Duration.ofMinutes(1);
	private static final String SLACK_MESSAGE = "Receive only profile with profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d> has non-zero balances, trigger=%s cc: %s to reserve and withdraw balance amount";
    private static final String SLACK_MESSAGE_AMOUNT_LIMIT = "Receive only profile with profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d> has an incoming deposit greater than the allowed limits cc: %s to reserve and withdraw balance amount";
	private static final String SLACK_GROUP_INR_OPS = "<!subteam^SNZDWERRA>";

    private static final Map<String, Double> MAX_AMOUNT_LIMIT_CONFIGURATION = Map.of(
        SiteCurrency.USD.name(), 10000.0,
        SiteCurrency.GBP.name(), 8000.0,
        SiteCurrency.EUR.name(), 10000.0
    );

	public CheckResult runComplianceCheck(@NonNull Long profileId, String trigger) {
		if (hasEmptyBalances(profileId)) {
			return new CheckResult(true);
		}

		var message = String.format(SLACK_MESSAGE, profileId, profileId, trigger, SLACK_GROUP_INR_OPS);
		notificationService.notify(Notification.builder()
				.username("Compliance Check")
				.channel("#receive-only-monitoring")
				.text(message)
				.build());

		return new CheckResult(false);
	}

	@Transactional(rollbackFor = Exception.class)
	public void addReceiveOnlyComplianceCheckTask(@NonNull Long profileId, String trigger, UUID idempotenceId) {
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
				.setRunAfterTime(ZonedDateTime.now(ClockHolder.getClock()).plus(SCHEDULED_TASK_RUN_AFTER))
		);

		log.info("Added task to run compliance check for receive only profile with profileId={}, taskId={} and trigger={}", profileId, addTaskResponse.getTaskId(), trigger);
	}

	private boolean hasEmptyBalances(Long profileId) {
		AccountResponse accountResponse = balanceClient.getActiveAccount(profileId)
		                                               .orElseThrow(() -> new IllegalArgumentException("Unable to get balance account for profileId=" + profileId));

		return accountResponse.getBalances().stream()
				.map(BalanceWithBankDetailsValue::getAmount)
				.map(MoneyValue::getValue)
				.allMatch(value -> BigDecimal.ZERO.compareTo(value) >= 0);
	}

    public boolean isValidAmount(DepositEvent depositEvent) {
        Long profileId = depositEvent.getProfileId();
        MoneyValue source = depositEvent.getSource().getAmount();
        SiteCurrency sourceCurrency = source.getCurrency();
        BigDecimal sourceValue = source.getValue();

        if (!MAX_AMOUNT_LIMIT_CONFIGURATION.containsKey(sourceCurrency.name())) {
            log.warn("Unsupported currency provided: {}", sourceCurrency.name());
            return false;
        }

        if (sourceValue.compareTo(BigDecimal.valueOf(MAX_AMOUNT_LIMIT_CONFIGURATION.get(sourceCurrency.name()))) > 0) {
            var message = String.format(SLACK_MESSAGE_AMOUNT_LIMIT, profileId, profileId, SLACK_GROUP_INR_OPS);
            notificationService.notify(Notification.builder()
                .username("Compliance Check")
                .channel("#receive-only-monitoring")
                .text(message)
                .build());

            return false;
        }

        return true;
    }

	@Data
	public static class CheckResult {
		private final boolean isCheckSuccessful;
	}
}
