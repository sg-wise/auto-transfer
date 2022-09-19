package com.transferwise.autotransfer.client.balance;

import com.transferwise.autotransfer.client.ClientException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class BalanceClientException extends ClientException {
	private static String BALANCE_CLIENT = "BALANCE_CLIENT";

	public BalanceClientException(Throwable e) {
		super(e);
		this.clientName = BALANCE_CLIENT;
		this.originatorException = e;
	}
}
