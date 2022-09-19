package com.transferwise.autotransfer.client.accountDetails;

import com.transferwise.bouncer.client.webclient.BouncerAuthHeaderExchangeFilterFunction;
import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.HttpClientBuilderFactory;
import com.transferwise.common.servicecomms.webclient.WebClientBuilderFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
@RequiredArgsConstructor
public class AccountDetailsClientConfiguration {

    @Value("${transferwise.account-details.baseUri:http://account-details.envoy.tw.ee:10101}")
    private String baseUrl;

    private final WebClientBuilderFactory webClientBuilderFactory;
    private final HttpClientBuilderFactory httpClientBuilderFactory;
    private final BouncerAuthHeaderExchangeFilterFunction bouncerAuthHeaderExchangeFilterFunction;

    @Bean(name = "accountDetailsWebClient")
    public WebClient accountDetailsWebClient() {
        HttpClient httpClient = httpClientBuilderFactory.builder("accountDetails", ServiceClientUsage.FOR_INTERNAL_CALLS)
            .connectTimeout(Duration.ofMillis(500))
            .readTimeout(Duration.ofSeconds(10))
            .writeTimeout(Duration.ofSeconds(5))
            .build();

        return webClientBuilderFactory.builder(ServiceClientUsage.FOR_INTERNAL_CALLS, httpClient)
            .httpClient(httpClient)
            .baseUrl(baseUrl)
            .filter(bouncerAuthHeaderExchangeFilterFunction)
            .build();
    }
}
