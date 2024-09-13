package com.transferwise.autotransfer.receiveonly.tasks;

import com.wise.balance.interfaces.event.v2.DepositEvent;

import java.util.UUID;

public interface ReceiveOnlyDepositProcessor {
    enum ProcessingEventType {
        DEPOSIT,
        CANCEL_DEPOSIT,
        INVALID_DEPOSIT_AMOUNT,
        BLACKLISTED_CURRENCY,
        UNSUPPORTED_DEPOSIT_FLOW
    }
	 void execute(DepositEvent depositEvent, UUID idempotenceId, ProcessingEventType processingEventType);
}
