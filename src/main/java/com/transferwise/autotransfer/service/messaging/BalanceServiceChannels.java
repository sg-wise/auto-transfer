package com.transferwise.autotransfer.service.messaging;

import org.springframework.cloud.stream.annotation.Input;
import org.springframework.messaging.SubscribableChannel;

public interface BalanceServiceChannels {

	public static String BALANCE_DEPOSIT_EVENT = "balanceDeposit";


	@Input(BalanceServiceChannels.BALANCE_DEPOSIT_EVENT)
	SubscribableChannel balanceDeposit();
}
