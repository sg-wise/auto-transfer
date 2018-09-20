package com.transferwise.autotransfer.client.balance;


import com.transferwise.autotransfer.client.ClientException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class BalanceClientException extends ClientException {
	private static String BALANCE_CLIENT = "BALANCE_CLIENT";

	public BalanceClientException() {
		this.clientName = BALANCE_CLIENT;
	}

	public BalanceClientException(Exception e, String info, int errorCode) {
		this.clientName = BALANCE_CLIENT;
		this.errorCode = errorCode;
		this.info = info;
		this.e = e;
	}

	public BalanceClientException(Exception e, int errorCode) {
		this.clientName = BALANCE_CLIENT;
		this.errorCode = errorCode;
		this.e = e;
	}
}
