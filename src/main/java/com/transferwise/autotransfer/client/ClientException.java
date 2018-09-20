package com.transferwise.autotransfer.client;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.Nullable;

import javax.validation.constraints.Null;

@Slf4j
public class ClientException extends RuntimeException {
	protected String clientName = "EXTERNAL_CLIENT";
	protected Exception e;
	@Nullable
	protected int errorCode;
	@Nullable
	protected String info;

	public void print() {
		log.error("Error while calling client: {} \n  With ErrorCode: {} \n With Additional Info: {} \n With Exception: {}", clientName, errorCode, info, e);
	}
}
