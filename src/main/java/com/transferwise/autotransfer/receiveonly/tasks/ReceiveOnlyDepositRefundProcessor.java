package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository;
import com.transferwise.balance.api.command.CreateWithdrawalCommand;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.response.WithdrawalResponse;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.balance.api.vo.TransactionStateValue;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.transfer.api.entity.TransferDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static com.transferwise.autotransfer.persistence.model.AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_CHANNEL_TRANSFER;
import static com.transferwise.autotransfer.util.DepositEventUtil.getTransferIdFromDepositEvent;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositRefundProcessor implements ReceiveOnlyDepositProcessor {

	@Qualifier("non-cached")
	private final BalanceClient balanceClient;
	private final TransferClient transferClient;

	private final AutoTransferRepository autoTransferRepository;
	private final BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository;

	private final JsonConverter jsonConverter;

	@Transactional
	public void execute(DepositEvent depositEvent, UUID idempotenceId) {
		refundDepositTransfer(depositEvent, idempotenceId);
	}

	private void refundDepositTransfer(DepositEvent depositEvent, UUID idempotenceId) {

		log.info("Processing cancellation deposit={} for profile={}",
		         depositEvent.getStepId(), depositEvent.getProfileId());

		var depositTransfer =
				getTransferIdFromDepositEvent(depositEvent)
						.flatMap(autoTransferRepository::findFirstByTransferIdOrderByIdDesc)
						.filter(at -> BALANCE_DEPOSIT_EVENT.name().equals(at.getSourceEventType()))
						.map(this::getDepositTransferIdForDepositAutoTransfer)
						.flatMap(transferClient::findById);

		if (depositTransfer.isEmpty()) {
			log.warn("Unable to find deposit transfer to refund for cancellation deposit={} for profile={}",
			         depositEvent.getStepId(), depositEvent.getProfileId());
			return;
		}

		var withdrawalResponse = withdrawFromBalanceAndRefundDeposit(depositTransfer.get(), depositEvent.getProfileId(), idempotenceId);
		persistWithdrawal(withdrawalResponse, depositTransfer.get());

		log.info("Created withdrawal with id={} for cancellation deposit={} for profile={}",
		         withdrawalResponse.getId(), depositEvent.getStepId(), depositEvent.getProfileId());
	}

	private WithdrawalResponse withdrawFromBalanceAndRefundDeposit(TransferDto depositTransfer, Long profileId, UUID idempotenceId) {
		var depositTransferId = depositTransfer.getId();
		var depositCurrency = SiteCurrency.findByCode(depositTransfer.getTargetCurrency());
		var depositAmount = depositTransfer.getTargetValue();

		return balanceClient.createWithdrawal(
				profileId, // todo: check how this works for direct payins from another profile's balance, where the depos
				UUID.nameUUIDFromBytes(("auto-transfer-balance-withdraw-" + idempotenceId.toString()).getBytes()),
				CreateWithdrawalCommand.builder()
				                       .allowedSources(List.of(depositCurrency))
				                       .amount(new MoneyValue(BigDecimal.valueOf(depositAmount), depositCurrency))
				                       .channelName(DEPOSIT_CHANNEL_TRANSFER)
				                       .channelReferenceId(depositTransferId.toString())
				                       .state(TransactionStateValue.COMPLETED)
				                       .build());
	}

	private void persistWithdrawal(WithdrawalResponse withdrawalResponse, TransferDto depositTransfer) {
		balanceDepositWithdrawalRepository.save(
				BalanceDepositWithdrawal.builder()
				                        .depositTransferId(depositTransfer.getId())
				                        .withdrawalTransactionId(withdrawalResponse.getId())
				                        .build());
	}

	private Long getDepositTransferIdForDepositAutoTransfer(AutoTransfer autoTransferRecord) {
		var depositEvent = jsonConverter.toObject(autoTransferRecord.getSourceEventMetadata(), DepositEvent.class);
		return getTransferIdFromDepositEvent(depositEvent).orElseThrow(
				() -> new IllegalArgumentException("Unable to get deposit transfer id"));
	}
}
