package com.transferwise.autotransfer.client.quote;

import com.transferwise.autotransfer.client.ClientException;

public class QuoteClientException extends ClientException {
	private static String CLIENT_NAME = "QUOTE_CLIENT";

	QuoteClientException() {
		this.clientName = CLIENT_NAME;
	}

	QuoteClientException(Exception e) {
		this.clientName = CLIENT_NAME;
		this.e = e;
	}

}
