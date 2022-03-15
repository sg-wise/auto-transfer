package com.transferwise.autotransfer.config.security;

import feign.Contract;
import feign.Logger;
import feign.RequestInterceptor;
import feign.Response;
import feign.codec.ErrorDecoder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.security.oauth2.client.feign.OAuth2FeignRequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.DefaultOAuth2ClientContext;
import org.springframework.security.oauth2.client.OAuth2ClientContext;

import static com.transferwise.autotransfer.config.security.ClientSecurityConfiguration.BouncerOauth2Properties;
import static com.transferwise.autotransfer.config.security.ClientSecurityConfiguration.bouncerJwtProtectedResource;

@Slf4j
@Import(ClientSecurityConfiguration.class)
public class FeignJwtClientConfiguration {

	@Autowired
	private BouncerOauth2Properties bouncerOauth2Properties;

	@Bean
	public Contract feignContract() {
		return new Contract.Default();
	}

	@Bean
	public Logger.Level level() {
		return Logger.Level.NONE;
	}

	@Bean
	public ErrorDecoder errorDecoder() {
		return new JwtClientErrorDecoder();
	}

	@Bean
	public RequestInterceptor bouncerOauthInterceptor() {
		return new OAuth2FeignRequestInterceptor(
				JwtClientContextHolder.INSTANCE.getClientContext(),
				bouncerJwtProtectedResource(bouncerOauth2Properties).get());
	}

	enum JwtClientContextHolder {
		INSTANCE;

		private OAuth2ClientContext clientContext;

		JwtClientContextHolder() {
			this.clientContext = new DefaultOAuth2ClientContext();
		}

		public OAuth2ClientContext getClientContext() {
			return clientContext;
		}
	}

	static class JwtClientErrorDecoder extends ClientErrorDecoder {
		@Override
		public Exception decode(String methodKey, Response response) {
			if (response.status() == 401) {
				JwtClientContextHolder.INSTANCE.getClientContext().setAccessToken(null);
			}
			return decodeToException(methodKey, response);
		}
	}
}
