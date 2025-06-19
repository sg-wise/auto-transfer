package com.transferwise.autotransfer.client.bankdetailspayment;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.HttpClientBuilderFactory;
import com.transferwise.common.servicecomms.webclient.WebClientBuilderFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
public class BankDetailsPaymentConfiguration {
    private final WebClientBuilderFactory webClientBuilderFactory;
    private final HttpClientBuilderFactory httpClientBuilderFactory;

    @Value("${transferwise.bank-details-payment.baseUri:http://bank-details-payment.envoy.tw.ee:10101}")
    private String baseUrl;

    public BankDetailsPaymentConfiguration(WebClientBuilderFactory webClientBuilderFactory, HttpClientBuilderFactory httpClientBuilderFactory) {
        this.webClientBuilderFactory = webClientBuilderFactory;
        this.httpClientBuilderFactory = httpClientBuilderFactory;
    }

    @Bean
    public WebClient bankDetailsServiceWebClient() {
        HttpClient httpClient = httpClientBuilderFactory.builder("bank-details-payment-client", ServiceClientUsage.FOR_INTERNAL_CALLS)
            .connectTimeout(Duration.ofMillis(500))
            .readTimeout(Duration.ofSeconds(10))
            .writeTimeout(Duration.ofSeconds(5))
            .build();

        return webClientBuilderFactory.builder(ServiceClientUsage.FOR_INTERNAL_CALLS, httpClient)
            .httpClient(httpClient)
            .baseUrl(baseUrl)
            .build();
    }

    @Bean
    public BankDetailsPaymentClient bankDetailsService(ServiceCallManager serviceCallManager) {
        return new RestBankDetailsPaymentClient(serviceCallManager, bankDetailsServiceWebClient()) {
        };
    }
}
