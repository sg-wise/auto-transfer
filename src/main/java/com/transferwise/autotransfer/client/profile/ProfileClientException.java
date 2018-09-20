package com.transferwise.autotransfer.client.profile;

import com.transferwise.autotransfer.client.ClientException;

public class ProfileClientException extends ClientException  {
	private static String CLIENT_NAME = "PROFILE_CLIENT";

	ProfileClientException() {
		this.clientName = CLIENT_NAME;
	}

	ProfileClientException(Exception e) {
		this.clientName = CLIENT_NAME;
		this.e = e;
	}

}
