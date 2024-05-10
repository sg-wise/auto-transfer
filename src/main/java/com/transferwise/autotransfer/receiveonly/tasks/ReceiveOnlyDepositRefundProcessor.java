package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.inrorchestrator.client.InrOrchestratorClient;
import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.TransactionStateValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.persistence.model.AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_CHANNEL_TRANSFER;
import static com.transferwise.autotransfer.util.BorderlessDepositUtil.getTransferIdFromDepositEvent;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositRefundProcessor implements ReceiveOnlyDepositProcessor {

	@Qualifier("non-cached")
	private final BalanceClient balanceClient;
	private final TransferClient transferClient;
    private final NinjasClient ninjasClient;
    private final InrOrchestratorClient inrOrchestratorClient;

    private final AutoTransferRepository autoTransferRepository;
	private final BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository;
	private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final ReceiveOnlyNotificationHandler receiveOnlyNotificationHandler;

    private static final String RECEIVE_INR_INVALID_DEPOSIT_AMOUNT = "receive-inr-invalid-deposit-amount";
    private static final String RECEIVE_INR_BLACKLISTED_CURRENCY = "receive-inr-blacklisted-currency";
    private static final String RECEIVE_INR_TRANSFER_CANCEL = "receive-inr-transfer-cancel";
    private static final String MINIMUM_AMOUNT_LIMIT_TYPE = "minimum";
    private static final String MAXIMUM_AMOUNT_LIMIT_TYPE = "maximum";

	@Transactional
	public void execute(DepositEvent depositEvent, UUID idempotenceId, ProcessingEventType processingEventType) {
        Optional<Long> depositTransferId = Optional.empty();
        if (ProcessingEventType.CANCEL_DEPOSIT.equals(processingEventType)) {
            depositTransferId = fetchTransferIdFromRepository(depositEvent);
        } else if (List.of(ProcessingEventType.INVALID_DEPOSIT_AMOUNT, ProcessingEventType.BLACKLISTED_CURRENCY).contains(processingEventType)) {
            depositTransferId = getTransferIdFromDepositEvent(depositEvent);
        }

        var depositTransfer = depositTransferId.flatMap(transferClient::findById);
        if (depositTransfer.isEmpty()) {
            log.warn("Unable to find deposit transfer to refund for deposit={} for profile={}",
                depositEvent.getStepId(), depositEvent.getProfileId());
            return;
        }
        getTagName(processingEventType).ifPresent(tagName -> addTransferTag(depositTransfer.get().getId(), tagName));
		refundDepositTransfer(depositEvent, depositTransfer.get(), idempotenceId);
        if (ProcessingEventType.INVALID_DEPOSIT_AMOUNT.equals(processingEventType)) {
            sendInvalidAmountAutoCancellationNotification(depositEvent, depositTransfer.get());
        }
	}

	private void refundDepositTransfer(DepositEvent depositEvent, TransferDto depositTransfer, UUID idempotenceId) {

		log.info("Processing refund for deposit={} for profile={}",
		         depositEvent.getStepId(), depositEvent.getProfileId());

		var withdrawalResponse = withdrawFromBalanceAndRefundDeposit(depositTransfer, depositEvent.getProfileId(), idempotenceId);
		persistWithdrawal(withdrawalResponse, depositTransfer);

		log.info("Created withdrawal with id={} for cancellation deposit={} for profile={}",
		         withdrawalResponse.getId(), depositEvent.getStepId(), depositEvent.getProfileId());
	}

    private Optional<Long> fetchTransferIdFromRepository(DepositEvent depositEvent) {
        return getTransferIdFromDepositEvent(depositEvent)
                .flatMap(autoTransferRepository::findFirstByTransferIdOrderByIdDesc)
                .filter(at -> BALANCE_DEPOSIT_EVENT.name().equals(at.getSourceEventType()))
                .map(this::getDepositTransferIdForDepositAutoTransfer);
    }

	private WithdrawalResponse withdrawFromBalanceAndRefundDeposit(TransferDto depositTransfer, Long profileId, UUID idempotenceId) {
		var depositTransferId = depositTransfer.getId();
		var depositCurrency = SiteCurrency.findByCode(depositTransfer.getTargetCurrency());
		var depositAmount = depositTransfer.getTargetValue();

		return balanceClient.createWithdrawal(
				profileId,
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

    private void addTransferTag(Long transferId, String tagName) {
        try {
            var response = ninjasClient.addTransferTag(transferId, tagName);
            if (response.isEmpty() || Boolean.FALSE.equals(response.get().getSuccess())) {
                log.info("Unable to add tag: {} on transfer: {}", tagName, transferId);
                return;
            }
            log.info("Successfully added tag: {} on transfer: {}", tagName, transferId);
        } catch (Exception e) {
            log.info("Error in adding tag: {} on transfer: {}. Failed with error: {}", tagName, transferId, e.getMessage(), e);
        }
    }

    private Optional<String> getTagName(ProcessingEventType processingEventType) {
        String tagName = "";
        if (processingEventType.equals(ProcessingEventType.CANCEL_DEPOSIT)) {
            tagName = RECEIVE_INR_TRANSFER_CANCEL;
        } else if (processingEventType.equals(ProcessingEventType.INVALID_DEPOSIT_AMOUNT)) {
            tagName = RECEIVE_INR_INVALID_DEPOSIT_AMOUNT;
        }else if (processingEventType.equals(ProcessingEventType.BLACKLISTED_CURRENCY)) {
            tagName = RECEIVE_INR_BLACKLISTED_CURRENCY;
        }
        if (StringUtils.isBlank(tagName)) {
            log.info("Invalid processing event type: {}. Skipping adding tag", processingEventType);
            return Optional.empty();
        }
        return Optional.of(tagName);
    }

    private void sendInvalidAmountAutoCancellationNotification(DepositEvent depositEvent, TransferDto depositTransfer) {
        if (BorderlessDepositUtil.isAllowedForMicroDeposit(depositTransfer.getTargetCurrency(), depositTransfer.getTargetValue())) {
            // Don't send notifications for micro-deposits
            return;
        }
        AmountLimitResponse amountLimitResponseOptional = null;
        try {
            amountLimitResponseOptional = inrOrchestratorClient.getAmountLimits(depositTransfer.getSourceCurrency()).block();
        } catch (Exception ex) {
            log.warn("Exception fetching live amount limits from inr-orchestrator for transfer={}", depositTransfer.getId());
        }
        var amountLimitConfiguration = BorderlessDepositUtil.getAmountConfiguration(amountLimitResponseOptional, depositTransfer.getTargetCurrency());
        if (amountLimitConfiguration.isEmpty()) {
            log.warn("No configuration exists for deposit transfer currency: {}. Marking task as done", depositTransfer.getTargetCurrency());
            return;
        }

        var amountLimitType = MINIMUM_AMOUNT_LIMIT_TYPE;
        var amountLimit = AmountInformationPayload.builder().amount(BigDecimal.valueOf(amountLimitConfiguration.get().getMinAmountLimit()))
            .currency(depositTransfer.getTargetCurrency()).build();
        if (depositTransfer.getTargetValue() > amountLimitConfiguration.get().getMaxAmountLimit()) {
            amountLimitType = MAXIMUM_AMOUNT_LIMIT_TYPE;
            amountLimit.setAmount(BigDecimal.valueOf(amountLimitConfiguration.get().getMaxAmountLimit()));
        }

        receiveOnlyNotificationHandler.sendInvalidAmountCancellationNotification(depositEvent, depositTransfer, amountLimitType, amountLimit);
    }
}
