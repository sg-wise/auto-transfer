package com.transferwise.autotransfer.service.messaging;

import org.springframework.cloud.stream.annotation.Input;
import org.springframework.messaging.SubscribableChannel;

public interface BalanceServiceChannels {

	String BALANCE_DEPOSIT_EVENT = "balanceDeposit";

	enum TaskType {
		DEPOSIT_TRANSACTION
	};

	@Input(BalanceServiceChannels.BALANCE_DEPOSIT_EVENT)
	SubscribableChannel balanceDeposit();
}
