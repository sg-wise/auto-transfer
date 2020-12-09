package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.ClientException;

public class TransferClientException extends ClientException {
	public TransferClientException(Exception e) {
		super(e);
		this.originatorException = e;
	}

	public TransferClientException(String message) { super(message); }
}
