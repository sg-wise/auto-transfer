package com.transferwise.autotransfer.config.security;

import com.netflix.hystrix.exception.ExceptionNotWrappedByHystrix;
import com.transferwise.common.feign.RetryAwareException;
import feign.FeignException;

import java.util.Map;

public class ClientErrorException extends FeignException implements RetryAwareException, ExceptionNotWrappedByHystrix {

	private Map body;

	ClientErrorException(int status, String message, Map body) {
		this(status, message);
		this.body = body;
	}

	ClientErrorException(int status, String message) {
		super(status, message, null);
	}

	public Map getBody() {
		return this.body;
	}

	@Override
	public boolean shouldRetry() {
		return status() == 401;
	}
}
