package com.transferwise.autotransfer.config.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.transferwise.common.feign.OauthAwareErrorDecoder;
import feign.Response;
import feign.Util;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class ClientErrorDecoder extends OauthAwareErrorDecoder {

	@Override
	public Exception decodeToException(String methodKey, Response response) {
		return new ClientErrorException(
				response.status(),
				String.format("status %s reading %s", response.status(), methodKey),
				null,
				extractBody(response)
		);
	}

	private Map extractBody(Response response) {
		if (response.body() == null) {
			return new HashMap();
		}
		try {
			return new ObjectMapper().readValue(Util.toString(response.body().asReader()), Map.class);
		} catch (IOException ignored) {
			return new HashMap();
		}
	}
}
