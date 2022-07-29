package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;

import java.util.Set;

public interface ReceiveOnlyProfileHandler {
	boolean handlesProfile(Profile profile);
	Account getPayoutRecipient(Profile profile);
	Set<TransferAttribute> getAdditionalTransferAttributes(Profile profile);
	String getPaymentReference(DepositEvent depositEvent);
	default void postProcessTransfer(DepositEvent depositEvent, PublicTransferDto createdTransfer) {}
}
