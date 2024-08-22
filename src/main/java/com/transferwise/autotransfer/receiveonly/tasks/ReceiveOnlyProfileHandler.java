package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferStatus;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.discount.client.domain.discount.CreateFeeCreditDto;

import java.util.Optional;
import java.util.Set;

import static com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositProcessor.ProcessingEventType;

public interface ReceiveOnlyProfileHandler {
	boolean handlesProfile(Profile profile);
	Account getPayoutRecipient(Profile profile);
	Set<TransferAttribute> getAdditionalTransferAttributes(Profile profile);
	String getPaymentReference(DepositEvent depositEvent);
	default void postProcessTransfer(DepositEvent depositEvent, PublicTransferDto createdTransfer) {}
	default Optional<CreateFeeCreditDto> getFeeCredit(DepositEvent depositEvent, Profile profile) {
		return Optional.empty();
	}
	default boolean shouldFundTransfer(DepositEvent depositEvent, PublicTransferDto createdTransfer) {
		return TransferStatus.INCOMING_PAYMENT_WAITING.equals(createdTransfer.getStatus());
	}
	Optional<BorderlessDepositUtil.AmountLimit> getDepositAmountLimits(DepositEvent depositEvent, TransferDto depositTransfer);
	default Optional<String> getRefundedDepositTransferTag(TransferDto depositTransfer, ProcessingEventType processingEventType) {
		return Optional.empty();
	}
	default void postRefundTransfer(DepositEvent depositEvent, TransferDto depositTransfer, ProcessingEventType processingEventType) {}
}
