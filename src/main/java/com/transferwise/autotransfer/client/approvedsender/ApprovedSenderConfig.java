package com.transferwise.autotransfer.client.approvedsender;

import com.transferwise.bouncer.client.webclient.BouncerAuthHeaderExchangeFilterFunction;
import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.HttpClientBuilderFactory;
import com.transferwise.common.servicecomms.webclient.WebClientBuilder;
import com.transferwise.common.servicecomms.webclient.WebClientDefaults;
import java.time.Duration;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.reactive.function.client.WebClient;

import javax.validation.constraints.NotBlank;
import reactor.netty.http.client.HttpClient;

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(ApprovedSenderConfig.Properties.class)
public class ApprovedSenderConfig {
	private static final int DEFAULT_CONNECT_TIME_OUT_MILLISECONDS = 500;
	private static final int DEFAULT_READ_TIME_OUT_SECONDS = 10;
	private static final int DEFAULT_WRITE_TIME_OUT_SECONDS = 5;
	
	private final WebClientDefaults webClientDefaults;
	private final BouncerAuthHeaderExchangeFilterFunction bouncerFilter;
	private final HttpClientBuilderFactory httpClientBuilderFactory;

	@Bean
	@Qualifier("webApprovedSenderClient")
	public WebClient approvedSenderWebClient(ApprovedSenderConfig.Properties properties) {
		HttpClient httpClient = httpClientBuilderFactory
				.builder("approved-sender-accounts-client", ServiceClientUsage.FOR_INTERNAL_CALLS)
				.connectTimeout(Duration.ofMillis(DEFAULT_CONNECT_TIME_OUT_MILLISECONDS))
				.readTimeout(Duration.ofSeconds(DEFAULT_READ_TIME_OUT_SECONDS))
				.writeTimeout(Duration.ofSeconds(DEFAULT_WRITE_TIME_OUT_SECONDS))
				.build();
		
		return WebClientBuilder.create(webClientDefaults, ServiceClientUsage.FOR_INTERNAL_CALLS)
				.httpClient(httpClient)
				.baseUrl(properties.getUrl())
				.filter(bouncerFilter)
				.build();
	}

	@Data
	@Validated
	@ConfigurationProperties("approved-sender-accounts")
	public static class Properties {

		@NotBlank
		private String url = "http://approved-sender-accounts.envoy.tw.ee:10101";
	}
}
