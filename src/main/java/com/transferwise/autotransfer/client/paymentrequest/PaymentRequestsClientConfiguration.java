package com.transferwise.autotransfer.client.paymentrequest;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class PaymentRequestsClientConfiguration {
    @Bean
    @Qualifier("cached")
    public PaymentRequestsClient cachedPaymentRequestClient(@Qualifier("non-cached") PaymentRequestsClient paymentRequestClient) {
        return new CachedPaymentRequestsClient(paymentRequestClient);
    }
}
