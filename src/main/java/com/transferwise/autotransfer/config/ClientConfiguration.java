package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.config.security.ClientSecurityConfiguration;
import com.transferwise.rest.RestTemplateBuilder;
import com.transferwise.rest.httpclient.HttpClientBuilder;
import com.transferwise.rest.httpclient.IHttpClientBuilder;
import com.transferwise.rest.xrequestid.XRequestIdInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestTemplate;

@Configuration
@Import(ClientSecurityConfiguration.class)
public class ClientConfiguration {
	@Value("${transferwise.http.request.timeout:6000000}")
	private Integer httpRequestTimeout;

	@Value("${transferwise.http.connection.timeout:5000000}")
	private Integer httpConnectionTimeout;

	@Value("${rest-template.socket-timeout.ms:500000}")
	private Integer readTimeoutMs;

	@Value("${transferwise.payin.baseUri:http://payin-service.envoy.tw.ee:10101}")
	private String payinBaseUri;

	@Value("${transferwise.deposit-account.baseUri:http://deposit-account.envoy.tw.ee:10101}")
	private String depositAccountBaseUri;

	@Value("${transferwise.account-details.baseUri:http://account-details.envoy.tw.ee:10101}")
	private String accountDetailsBaseUri;

	@Value("${transferwise.asia-gateway.baseUri:http://asia-gateway.envoy.tw.ee:10101}")
	private String asiaGatewayBaseUri;

	@Value("${transferwise.user-security.baseUri:http://user-security.envoy.tw.ee:10101}")
	private String userSecurityBaseUri;

	@Value("${transferwise.ninja.baseUri:http://ninjas.envoy.tw.ee:10101}")
	private String ninjasBaseUri;

	@Value("${transferwise.quote.baseUri:http://quote.envoy.tw.ee:10101}")
	private String quoteBaseUri;

	@Value("${transferwise.profile.baseUri:http://profile.envoy.tw.ee:10101}")
	private String profileBaseUri;

	@Value("${transferwise.balance.baseUri:http://balance.envoy.tw.ee:10101}")
	private String balanceBaseUri;

	@Value("${transferwise.public-transfer.baseUri:http://public-transfer.envoy.tw.ee:10101}")
	private String publicTransferBaseUri;

	@Value("${transferwise.self-service.baseUri:http://self-service.envoy.tw.ee:10101}")
	private String selfServiceBaseUri;

	@Value("${transferwise.identity.baseUri}")
	private String identityServiceBaseUri;

	@Autowired
	ClientSecurityConfiguration.BouncerOauth2Properties bouncerOauth2Properties;

	@Bean
	@Qualifier("accountDetailsRestTemplate")
	RestTemplate accountDetailsRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(accountDetailsBaseUri)
				.build();
	}

	@Bean
	@Qualifier("asiaGatewayRestTemplate")
	RestTemplate asiaGatewayRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(asiaGatewayBaseUri)
				.build();
	}

	@Bean
	@Qualifier("userSecurityRestTemplate")
	RestTemplate userSecurityRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(userSecurityBaseUri)
				.build();
	}

	@Bean
	@Qualifier("profileRestTemplate")
	RestTemplate profileRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(profileBaseUri)
				.build();
	}

	@Bean
	@Qualifier("balanceRestTemplate")
	RestTemplate balanceRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(balanceBaseUri)
				.build();
	}

	@Bean
	@Qualifier("ninjasRestTemplate")
	RestTemplate ninjasRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(ninjasBaseUri)
				.build();
	}

	@Bean
	@Qualifier("payinRestTemplate")
	RestTemplate payinRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(payinBaseUri)
				.build();
	}

	@Bean
	@Qualifier("depositAccountRestTemplate")
	RestTemplate depositAccountRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(depositAccountBaseUri)
				.build();
	}

	@Bean
	@Qualifier("identityRestTemplate")
	RestTemplate identityRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(identityServiceBaseUri)
				.build();
	}

	@Bean
	@Qualifier("selfServiceRestTemplate")
	RestTemplate selfServiceRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(selfServiceBaseUri)
				.build();
	}

	@Bean
	@Qualifier("quoteRestTemplate")
	RestTemplate quoteRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(quoteBaseUri)
				.build();
	}

	@Bean
	@Qualifier("publicTransferRestTemplate")
	RestTemplate publicTransferRestTemplate() {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(ClientSecurityConfiguration.bouncerJwtProtectedResource(bouncerOauth2Properties))
				.withBaseUrl(publicTransferBaseUri)
				.build();
	}

	@Bean
	IHttpClientBuilder httpClientBuilder() {
		return HttpClientBuilder.aBuilder()
				.connectionTimeoutMs(httpConnectionTimeout)
				.readTimeoutMs(httpRequestTimeout);
	}

}
