package com.transferwise.autotransfer.client.transfer;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.profile.interfaces.Profile;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.util.UUID;

public interface TransferClient {
	UUID createTransfer(DepositEvent event, Long recipientId);
}
