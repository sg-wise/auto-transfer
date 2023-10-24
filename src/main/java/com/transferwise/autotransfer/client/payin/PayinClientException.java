package com.transferwise.autotransfer.client.payin;

import com.transferwise.autotransfer.client.ClientException;

public class PayinClientException extends ClientException {
	private static String PAYIN_CLIENT_NAME = "PAYIN_SERVICE";
    private final String payinStatus;

	public PayinClientException(Throwable e) {
		super(e);
        this.payinStatus = null;
		this.originatorException = e;
		this.clientName = PAYIN_CLIENT_NAME;
	}

    public PayinClientException(String status, String errorMessage) {
        super("Pay-in failed due to " + errorMessage);
        this.info = errorMessage;
        this.payinStatus = status;
        this.clientName = PAYIN_CLIENT_NAME;
    }
}
