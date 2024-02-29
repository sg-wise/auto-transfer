package com.transferwise.autotransfer.config;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.HttpClientBuilderFactory;
import com.transferwise.common.servicecomms.webclient.WebClientBuilderFactory;
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient;
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClientImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;


@Configuration
@RequiredArgsConstructor
public class DeliveryEstimatorConfiguration {
    private final WebClientBuilderFactory webClientBuilderFactory;

    private final HttpClientBuilderFactory httpClientBuilderFactory;

    @Value("${delivery-estimator.url}")
    private String baseUrl;

    @Bean
    public WebClient deliveryEstimatorWebClient() {
        HttpClient httpClient = httpClientBuilderFactory.builder("deliveryEstimator", ServiceClientUsage.FOR_INTERNAL_CALLS)
            .build();
        return webClientBuilderFactory.builder(ServiceClientUsage.FOR_INTERNAL_CALLS, httpClient)
            .baseUrl(baseUrl)
            .build();
    }

    @Bean
    public DeliveryEstimatorClient deliveryEstimatorClientImpl(WebClient deliveryEstimatorWebClient,
                                                               ServiceCallManager serviceCallManager) {
        return new DeliveryEstimatorClientImpl(deliveryEstimatorWebClient, serviceCallManager);
    }
}
