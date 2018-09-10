package com.transferwise.autotransfer.client.config;

import com.transferwise.autotransfer.client.config.ClientSecurityConfiguration.BouncerOauth2Properties;
import com.transferwise.common.feign.ClientContextHolder;
import feign.Contract;
import feign.Logger;
import feign.RequestInterceptor;
import feign.codec.ErrorDecoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.security.oauth2.client.feign.OAuth2FeignRequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static com.transferwise.autotransfer.client.config.ClientSecurityConfiguration.bouncerProtectedResource;


@Import(ClientSecurityConfiguration.class)
public class FeignClientConfiguration {

	@Autowired
	private BouncerOauth2Properties bouncerOauth2Properties;

	@Bean
	public Contract feignContract() {
		return new feign.Contract.Default();
	}

	@Bean
	public Logger.Level level() {
		return Logger.Level.NONE;
	}

	@Bean
	public RequestInterceptor bouncerOauthInterceptor() {
		return new OAuth2FeignRequestInterceptor(
				ClientContextHolder.INSTANCE.getClientContext(),
				bouncerProtectedResource(bouncerOauth2Properties)
		);
	}

	@Bean
	public ErrorDecoder errorDecoder() {
		return new ClientErrorDecoder();
	}
}

