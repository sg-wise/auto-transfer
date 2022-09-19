package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.bouncer.client.webclient.BouncerAuthHeaderExchangeFilterFunction;
import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.HttpClientBuilderFactory;
import com.transferwise.common.servicecomms.webclient.WebClientBuilderFactory;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

@Configuration
@RequiredArgsConstructor
public class DepositAccountClientConfiguration {

    @Value("${transferwise.deposit-account.baseUri:http://deposit-account.envoy.tw.ee:10101}")
    private String baseUrl;

    private final WebClientBuilderFactory webClientBuilderFactory;
    private final HttpClientBuilderFactory httpClientBuilderFactory;
    private final BouncerAuthHeaderExchangeFilterFunction bouncerAuthHeaderExchangeFilterFunction;

    @Bean(name = "depositAccountWebClient")
    public WebClient depositAccountWebClient() {
        HttpClient httpClient = httpClientBuilderFactory.builder("depositAccount", ServiceClientUsage.FOR_INTERNAL_CALLS)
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
