package com.transferwise.autotransfer.client.accountDetails;

import com.transferwise.autotransfer.client.ClientException;

public class AccountDetailsClientException extends ClientException  {
	private static String CLIENT_NAME = "ACCOUNT_DETAILS_CLIENT";

	AccountDetailsClientException() {
		this.clientName = CLIENT_NAME;
	}

	AccountDetailsClientException(Exception e) {
		this.clientName = CLIENT_NAME;
		this.e = e;
	}

}
