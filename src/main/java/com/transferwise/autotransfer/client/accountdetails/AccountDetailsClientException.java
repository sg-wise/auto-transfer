package com.transferwise.autotransfer.client.accountdetails;

import com.transferwise.autotransfer.client.ClientException;

public class AccountDetailsClientException extends ClientException  {
	private static String CLIENT_NAME = "ACCOUNT_DETAILS_CLIENT";

	public AccountDetailsClientException(Exception e) {
		super(e);
		this.clientName = CLIENT_NAME;
		this.originatorException = e;
	}

}
