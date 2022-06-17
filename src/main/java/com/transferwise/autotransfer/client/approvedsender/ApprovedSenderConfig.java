package com.transferwise.autotransfer.client.approvedsender;

import com.transferwise.bouncer.client.webclient.BouncerAuthHeaderExchangeFilterFunction;
import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.WebClientBuilder;
import com.transferwise.common.servicecomms.webclient.WebClientDefaults;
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

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(ApprovedSenderConfig.Properties.class)
public class ApprovedSenderConfig {
	private final WebClientDefaults webClientDefaults;
	private final BouncerAuthHeaderExchangeFilterFunction bouncerFilter;

	@Bean
	@Qualifier("webApprovedSenderClient")
	public WebClient approvedSenderWebClient(ApprovedSenderConfig.Properties properties) {
		return WebClientBuilder.create(webClientDefaults, ServiceClientUsage.FOR_INTERNAL_CALLS)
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
