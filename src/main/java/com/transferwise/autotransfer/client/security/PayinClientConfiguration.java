package com.transferwise.autotransfer.client.security;

import com.transferwise.autotransfer.client.security.ClientSecurityConfiguration;
import com.transferwise.autotransfer.client.security.ClientSecurityContextHolder;
import com.transferwise.boot.security.TwSecurityAutoConfiguration;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.config.SocketConfig;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2RestTemplate;
import org.springframework.security.oauth2.client.token.grant.client.ClientCredentialsAccessTokenProvider;
import org.springframework.security.oauth2.client.token.grant.client.ClientCredentialsResourceDetails;
import org.springframework.web.client.RestTemplate;

@Import(ClientSecurityConfiguration.class)
@Configuration
public class PayinClientConfiguration {

	@Autowired
	ClientSecurityConfiguration.BouncerOauth2Properties bouncerOauth2Properties;

	@Bean
	@Qualifier("payinRestTemplate")
	@LoadBalanced
	public RestTemplate payinClientRestTemplate() {

		ClientCredentialsResourceDetails jwtResource = ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties);

		OAuth2RestTemplate restTemplate = new OAuth2RestTemplate(jwtResource,
				ClientSecurityContextHolder.INSTANCE_JWT.getClientContext());

		SimpleClientHttpRequestFactory httpRequestFactory = new SimpleClientHttpRequestFactory();
		httpRequestFactory.setConnectTimeout(500);
		httpRequestFactory.setReadTimeout(2000);

		ClientCredentialsAccessTokenProvider accessTokenProvider = new ClientCredentialsAccessTokenProvider();
		accessTokenProvider.setRequestFactory(httpRequestFactory);

		restTemplate.setRequestFactory(createRequestFactory(3000, 10000, 150));
		restTemplate.setAccessTokenProvider(accessTokenProvider);
		//	restTemplate.setErrorHandler(new ClientErrorDecoder(jwtResource));

		return restTemplate;
	}


	private static HttpComponentsClientHttpRequestFactory createRequestFactory(int connectionTimeoutMs, int readTimeoutMs, int maxParallelConnections) {
		RequestConfig defaultRequestConfig = RequestConfig.custom()
				.setConnectTimeout(connectionTimeoutMs)
				.setConnectionRequestTimeout(connectionTimeoutMs)
				.setSocketTimeout(readTimeoutMs)
				.build();

		SocketConfig defaultSocketConfig = SocketConfig.custom()
				.setSoTimeout(connectionTimeoutMs)
				.build();

		CloseableHttpClient httpClient = HttpClientBuilder.create()
				.setMaxConnPerRoute(maxParallelConnections)
				.setMaxConnTotal(maxParallelConnections)
				.setDefaultRequestConfig(defaultRequestConfig)
				.setDefaultSocketConfig(defaultSocketConfig)
				.disableAutomaticRetries()
				.disableCookieManagement()
				.build();

		HttpComponentsClientHttpRequestFactory requestFactory = new HttpComponentsClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(readTimeoutMs);
		requestFactory.setConnectTimeout(connectionTimeoutMs);

		return requestFactory;
	}
}
