package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.paymentrequest.CachedPaymentRequestClient;
import com.transferwise.autotransfer.client.paymentrequest.PaymentRequestClient;
import com.transferwise.common.bouncerjwtclient.BouncerJwt;
import com.transferwise.rest.RestTemplateBuilder;
import com.transferwise.rest.httpclient.HttpClientBuilder;
import com.transferwise.rest.httpclient.IHttpClientBuilder;
import com.transferwise.rest.xrequestid.XRequestIdInterceptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class ClientConfiguration {

    @Value("${transferwise.http.request.timeout:6000000}")
    private Integer httpRequestTimeout;

    @Value("${transferwise.http.connection.timeout:5000000}")
    private Integer httpConnectionTimeout;

    @Value("${transferwise.feature.baseUri:http://feature-service.envoy.tw.ee:10101}")
    private String featureServiceBaseUri;

    @Value("${transferwise.payment-request.baseUri:http://payment-request.envoy.tw.ee:10101}")
    private String paymentRequestServiceBaseUri;

    @Value("${transferwise.payout-coordinator.baseUri:http://payout-coordinator.envoy.tw.ee:10101}")
    private String payoutCoordinatorBaseUri;

    @Bean
    @BouncerJwt
    @Qualifier("featureServiceRestTemplate")
    RestTemplate featureServiceRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(featureServiceBaseUri)
                .build();
    }

    @Bean
    // no bouncer jwt - as payment request is using tw-spiffe-security
    @Qualifier("paymentRequestRestTemplate")
    RestTemplate paymentRequestRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(paymentRequestServiceBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("payoutCoordinatorRestTemplate")
    RestTemplate payoutCoordinatorRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(payoutCoordinatorBaseUri)
                .build();
    }

    @Bean
    IHttpClientBuilder httpClientBuilder() {
        return HttpClientBuilder.aBuilder()
                .connectionTimeoutMs(httpConnectionTimeout)
                .readTimeoutMs(httpRequestTimeout);
    }

    @Bean
    @Qualifier("cached")
    public PaymentRequestClient cachedPaymentRequestClient(@Qualifier("non-cached") PaymentRequestClient paymentRequestClient) {
        return new CachedPaymentRequestClient(paymentRequestClient);
    }
}
