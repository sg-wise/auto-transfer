package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.infrastructure.service.RefundTransferService;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.persistence.model.AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT;
import static com.transferwise.autotransfer.util.BorderlessDepositUtil.getTransferIdFromDepositEvent;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositRefundProcessor implements ReceiveOnlyDepositProcessor {

	private final TransferClient transferClient;

    private final AutoTransferRepository autoTransferRepository;
	private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final ReceiveOnlyProfileHandlerProvider receiveOnlyProfileHandlerProvider;
    private final RefundTransferService refundTransferService;

	@Transactional
	public void execute(DepositEvent depositEvent, UUID idempotenceId, ProcessingEventType processingEventType) {
        Optional<Long> depositTransferId = Optional.empty();
        if (ProcessingEventType.CANCEL_DEPOSIT.equals(processingEventType)) {
            depositTransferId = fetchTransferIdFromRepository(depositEvent);
        } else if (List.of(ProcessingEventType.INVALID_DEPOSIT_AMOUNT, ProcessingEventType.BLACKLISTED_CURRENCY,
            ProcessingEventType.UNSUPPORTED_DEPOSIT_FLOW).contains(processingEventType)) {
            depositTransferId = getTransferIdFromDepositEvent(depositEvent);
        }

        var depositTransfer = depositTransferId.flatMap(transferClient::findById);
        if (depositTransfer.isEmpty()) {
            log.warn("Unable to find deposit transfer to refund for deposit={} for profile={}",
                depositEvent.getStepId(), depositEvent.getProfileId());
            return;
        }

        var profileHandler = receiveOnlyProfileHandlerProvider.getApplicableProfileHandler(depositEvent.getProfileId());
        profileHandler.getRefundedDepositTransferTag(depositTransfer.get(), processingEventType).ifPresent(tagName -> {
            refundTransferService.addTransferTag(depositTransfer.get().getId(), tagName);
        });
        refundTransferService.refundDepositTransfer(depositEvent, depositTransfer.get(), idempotenceId);
        profileHandler.postRefundTransfer(depositEvent, depositTransfer.get(), processingEventType);
	}

    private Optional<Long> fetchTransferIdFromRepository(DepositEvent depositEvent) {
        return getTransferIdFromDepositEvent(depositEvent)
                .flatMap(autoTransferRepository::findFirstByTransferIdOrderByIdDesc)
                .filter(at -> BALANCE_DEPOSIT_EVENT.name().equals(at.getSourceEventType()))
                .map(this::getDepositTransferIdForDepositAutoTransfer);
    }

	private Long getDepositTransferIdForDepositAutoTransfer(AutoTransfer autoTransferRecord) {
		var depositEvent = jsonConverter.toObject(autoTransferRecord.getSourceEventMetadata(), DepositEvent.class);
		return getTransferIdFromDepositEvent(depositEvent).orElseThrow(
				() -> new IllegalArgumentException("Unable to get deposit transfer id"));
	}

}
