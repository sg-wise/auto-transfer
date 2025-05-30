package com.transferwise.autotransfer.client.quote;

import com.transferwise.autotransfer.client.ClientException;

public class QuoteClientException extends ClientException {
	private static String CLIENT_NAME = "QUOTE_CLIENT";

	public QuoteClientException(Throwable e) {
		super(e);
		this.clientName = CLIENT_NAME;
		this.originatorException = e;
	}

}
