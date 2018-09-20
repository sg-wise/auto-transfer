package com.transferwise.autotransfer.client.webapp;

import com.transferwise.autotransfer.client.ClientException;

public class NinjasClientException extends ClientException  {
	private static String CLIENT_NAME = "NINJAS_CLIEBT";

	NinjasClientException() {
		this.clientName = CLIENT_NAME;
	}

	NinjasClientException(Exception e) {
		this.clientName = CLIENT_NAME;
		this.e = e;
	}

}
