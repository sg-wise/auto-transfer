package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.util.LogUtil;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.TRANSFER_CANCELLED_STATES;
import static com.transferwise.autotransfer.util.DepositEventUtil.getTransferIdFromDepositEvent;


@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositTaskProcessor implements ISyncTaskProcessor {

	@Qualifier("cached")
	private final BalanceClient balanceClient;

	@Qualifier("receiveOnlyDepositAutoTransferProcessor")
	private final ReceiveOnlyDepositProcessor payoutToLocalAccount;

	@Qualifier("receiveOnlyDepositRefundProcessor")
	private final ReceiveOnlyDepositProcessor refundBackToSender;

	private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;

	private final TransferClient transferClient;

	private final JsonConverter jsonConverter;
	private final MeterRegistry meterRegistry;

	private final ProcessResult DONE =
			new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);

	private final FeatureServiceClient featureServiceClient;

	private static final String SKIP_AUTO_TRANSFER_FOR_PROFILE = "SKIP_AUTO_TRANSFER_FOR_PROFILE";

	@Override
	public ProcessResult process(ITask task) {
		var success = false;
		try {
			var depositEvent = jsonConverter.toObject(task.getData(), DepositEvent.class);
			var result = LogUtil.wrap(
					"depositStepId", depositEvent.getStepId().toString(),
					"profileId", depositEvent.getProfileId().toString(),
					"depositChannelName", depositEvent.getChannel().getName(),
					"depositChannelReference", depositEvent.getChannel().getReferenceId(),
					() -> processInternal(depositEvent, task.getId()));

			success = true;
			return result;
		} finally {
			meterRegistry.counter("process_receive_only_deposit", "success", String.valueOf(success)).increment();
		}
	}

	public ProcessResult processInternal(DepositEvent depositEvent, UUID idempotenceId) {

		var profileId = depositEvent.getProfileId();
		if (!balanceClient.isProfileReceiveOnlyEligible(profileId)) {
			log.info("Skip processing of deposit event as profile is not RECEIVE_ONLY");
			return DONE;
		}

		if(featureServiceClient.isEnabledForProfile(SKIP_AUTO_TRANSFER_FOR_PROFILE, profileId)) {
			log.info("Skip processing of deposit event as profile {} is assigned to feature {}", profileId, SKIP_AUTO_TRANSFER_FOR_PROFILE);
			return DONE;
		}

        if (!receiveOnlyComplianceCheckService.isValidAmount(depositEvent)) {
            log.info("Skip processing of deposit event for profile {} as amount is not valid", profileId);
            return DONE;
        }

		try {
			if (isDepositDueToAutoTransferCancellation(depositEvent)) {
				refundBackToSender.execute(depositEvent, idempotenceId);
			} else {
				payoutToLocalAccount.execute(depositEvent, idempotenceId);
			}
		} finally {
			receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), idempotenceId);
		}

		return DONE;
	}

	@Override
	public boolean isTransactional(ITask task) {
		return false;
	}

	private boolean isDepositDueToAutoTransferCancellation(DepositEvent depositEvent) {
		return getTransferIdFromDepositEvent(depositEvent)
				.flatMap(transferClient::findById)
				.map(TransferDto::getState)
				.filter(TRANSFER_CANCELLED_STATES::contains)
				.isPresent();
	}
}
