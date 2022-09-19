package com.transferwise.autotransfer.client.usersecurity;

import com.transferwise.autotransfer.client.ClientException;

public class UserSecurityClientException extends ClientException {
	private static String CLIENT_NAME = "USER_SECURITY_CLIENT";

	public UserSecurityClientException(Throwable e) {
		super(e);
		this.clientName = CLIENT_NAME;
		this.originatorException = e;
	}
}