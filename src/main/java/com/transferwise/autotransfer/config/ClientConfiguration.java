package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient;
import com.transferwise.autotransfer.client.paymentrequest.CachedPaymentRequestClient;
import com.transferwise.autotransfer.client.paymentrequest.PaymentRequestClient;
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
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

    @Value("${transferwise.transfer.baseUri:http://transfer.envoy.tw.ee:10101}")
    private String transferBaseUri;

    @Value("${transferwise.feature.baseUri:http://feature-service.envoy.tw.ee:10101}")
    private String featureServiceBaseUri;

    @Value("${transferwise.self-service.baseUri:http://self-service.envoy.tw.ee:10101}")
    private String selfServiceBaseUri;

    @Value("${transferwise.identity.baseUri:http://identity-service.envoy.tw.ee:10101}")
    private String identityServiceBaseUri;

    @Value("${transferwise.payment-request.baseUri:http://payment-request.envoy.tw.ee:10101}")
    private String paymentRequestServiceBaseUri;

    @Value("${transferwise.payout-coordinator.baseUri:http://payout-coordinator.envoy.tw.ee:10101}")
    private String payoutCoordinatorBaseUri;

    @Bean
    @BouncerJwt
    @Qualifier("accountDetailsRestTemplate")
    RestTemplate accountDetailsRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(accountDetailsBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("asiaGatewayRestTemplate")
    RestTemplate asiaGatewayRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(asiaGatewayBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("userSecurityRestTemplate")
    RestTemplate userSecurityRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(userSecurityBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("profileRestTemplate")
    RestTemplate profileRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(profileBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("balanceRestTemplate")
    RestTemplate balanceRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(balanceBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("ninjasRestTemplate")
    RestTemplate ninjasRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(ninjasBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("payinRestTemplate")
    RestTemplate payinRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(payinBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("depositAccountRestTemplate")
    RestTemplate depositAccountRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(depositAccountBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("identityRestTemplate")
    RestTemplate identityRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(identityServiceBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("selfServiceRestTemplate")
    RestTemplate selfServiceRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(selfServiceBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("quoteRestTemplate")
    RestTemplate quoteRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(quoteBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("publicTransferRestTemplate")
    RestTemplate publicTransferRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(publicTransferBaseUri)
                .build();
    }

    @Bean
    @BouncerJwt
    @Qualifier("transferRestTemplate")
    RestTemplate transferRestTemplate() {
        return RestTemplateBuilder.aBuilder()
                .withHttpClient(httpClientBuilder().build())
                .withInterceptor(new XRequestIdInterceptor())
                .withBaseUrl(transferBaseUri)
                .build();
    }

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
    public BalanceClient cachedBalanceClient(@Qualifier("non-cached") BalanceClient balanceClient) {
        return new CachedRestBalanceClient(balanceClient);
    }

    @Bean
    @Qualifier("cached")
    public ProfileClient cachedProfileClient(@Qualifier("non-cached") ProfileClient profileClient) {
        return new CachedRestProfileClient(profileClient);
    }

    @Bean
    @Qualifier("cached")
    public PaymentRequestClient cachedPaymentRequestClient(@Qualifier("non-cached") PaymentRequestClient paymentRequestClient) {
        return new CachedPaymentRequestClient(paymentRequestClient);
    }
}
