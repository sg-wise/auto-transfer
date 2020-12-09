package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.autotransfer.client.ClientException;

public class NinjasClientException extends ClientException  {
	private static String CLIENT_NAME = "NINJAS_CLIENT";

	NinjasClientException(Exception e) {
		super(e);
		this.clientName = CLIENT_NAME;
		this.originatorException = e;
	}

}
