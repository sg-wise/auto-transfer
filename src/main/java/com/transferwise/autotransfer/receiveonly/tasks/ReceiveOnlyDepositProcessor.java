package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.balance.api.event.v2.DepositEvent;

import java.util.UUID;

public interface ReceiveOnlyDepositProcessor {
	 void execute(DepositEvent depositEvent, UUID idempotenceId);
}
