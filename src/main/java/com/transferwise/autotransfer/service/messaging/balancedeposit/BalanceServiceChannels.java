package com.transferwise.autotransfer.service.messaging.balancedeposit;

import org.springframework.cloud.stream.annotation.Input;
import org.springframework.messaging.SubscribableChannel;

public interface BalanceServiceChannels {

	String BALANCE_DEPOSIT_EVENT = "balanceDeposit";
	String BALANCE_CHANNEL_NAME = "balance.transactionStep.deposit";

	@Input(BalanceServiceChannels.BALANCE_DEPOSIT_EVENT)
	SubscribableChannel balanceDeposit();
}
