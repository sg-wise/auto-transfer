package com.transferwise.autotransfer.receiveonly.tasks;

import com.wise.balance.interfaces.event.v2.DepositEvent;

import java.util.UUID;

public interface ReceiveOnlyDepositProcessor {
	 void execute(DepositEvent depositEvent, UUID idempotenceId);
}
