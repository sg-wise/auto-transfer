package com.transferwise.autotransfer.client.payin;

import com.transferwise.autotransfer.client.ClientException;

public class PayinClientException extends ClientException {
	private static String PAYIN_CLIENT_NAME = "PAYIN_SERVICE";

	public PayinClientException(Exception e) {
		super(e);
		this.originatorException = e;
		this.clientName = PAYIN_CLIENT_NAME;
	}
}
