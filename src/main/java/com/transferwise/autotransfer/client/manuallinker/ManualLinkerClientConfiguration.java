package com.transferwise.autotransfer.client.manuallinker;

import com.transferwise.bouncer.client.webclient.BouncerAuthHeaderExchangeFilterFunction;
import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.HttpClientBuilderFactory;
import com.transferwise.common.servicecomms.webclient.WebClientBuilder;
import com.transferwise.common.servicecomms.webclient.WebClientDefaults;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
@RequiredArgsConstructor
public class ManualLinkerClientConfiguration {
    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(100);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    private final WebClientDefaults webClientDefaults;
    private final HttpClientBuilderFactory httpClientBuilderFactory;
    private final BouncerAuthHeaderExchangeFilterFunction bouncerAuthHeaderExchangeFilterFunction;

    @Value("${manual-linker.url:http://manual-linker.envoy.tw.ee:10101}")
    private String manualLinkerBaseUrl;

    @Bean("manualLinkerWebClient")
    public WebClient linkStateWebClient() {
        HttpClient httpClient = httpClientBuilderFactory.builder("manual-linker", ServiceClientUsage.FOR_INTERNAL_CALLS)
            .connectTimeout(CONNECT_TIMEOUT)
            .readTimeout(READ_TIMEOUT)
            .build();
        return WebClientBuilder.create(webClientDefaults, ServiceClientUsage.FOR_INTERNAL_CALLS)
            .httpClient(httpClient)
            .baseUrl(manualLinkerBaseUrl)
            .filter(bouncerAuthHeaderExchangeFilterFunction)
            .build();
    }
}
