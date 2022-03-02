package com.transferwise.autotransfer.config.security;

import com.netflix.hystrix.exception.ExceptionNotWrappedByHystrix;
import com.transferwise.common.feign.RetryAwareException;
import feign.FeignException;

import java.util.Map;

public class ClientErrorException extends FeignException implements RetryAwareException, ExceptionNotWrappedByHystrix {

	private Map body;

	ClientErrorException(int status, String message, byte[] content, Map body) {
		super(status, message, content);
		this.body = body;
	}

	public Map getBody() {
		return this.body;
	}

	@Override
	public boolean shouldRetry() {
		return status() == 401;
	}
}
