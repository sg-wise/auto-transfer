package com.transferwise.autotransfer.client.balancebackoffice;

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
public class BalanceBackofficeClientConfiguration {

    private final WebClientBuilderFactory webClientBuilderFactory;
    private final HttpClientBuilderFactory httpClientBuilderFactory;
    @Value("${transferwise.balance-backoffice.baseUri:http://balance-backoffice.envoy.tw.ee:10101}")
    private String baseUrl;

    @Bean(name = "balanceBackofficeWebClient")
    public WebClient balanceWebClient() {
        HttpClient httpClient = httpClientBuilderFactory.builder("balance-backoffice", ServiceClientUsage.FOR_INTERNAL_CALLS)
            .connectTimeout(Duration.ofMillis(500))
            .readTimeout(Duration.ofSeconds(10))
            .writeTimeout(Duration.ofSeconds(5))
            .build();

        return webClientBuilderFactory.builder(ServiceClientUsage.FOR_INTERNAL_CALLS, httpClient)
            .httpClient(httpClient)
            .baseUrl(baseUrl)
            .build();
    }
}
