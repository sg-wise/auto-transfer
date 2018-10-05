package com.transferwise.autotransfer.tasks;

import com.transferwise.balance.api.event.DepositEvent;

public class DepositEventPrecondition extends EventPrecondition {

	public boolean satisfied(DepositEvent event, DepositEventPrecondition depositEventPrecondition) {
		return true;
	}
}
