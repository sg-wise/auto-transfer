package com.transferwise.autotransfer.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.Nullable;

@Slf4j
public class ClientException extends RuntimeException {
	protected String clientName = "EXTERNAL_CLIENT";
	protected Throwable originatorException;
	@Nullable
	protected int errorCode;
	@Nullable
	protected String info;

	public ClientException(Throwable t) {
		super(t);
	}

	public ClientException(String message) {
		super(message);
	}

	public void print() {
		log.error("Error while calling client: {} \n With Exception: {} e:{}", clientName, originatorException.getMessage(), originatorException);
	}

	public String getClient() {
		return this.clientName;
	}

	@Override
	public String getLocalizedMessage() {
		return originatorException.getLocalizedMessage();
	}
}
