package com.transferwise.autotransfer.client.paymentrequest;

import com.transferwise.payer.interfaces.PayerValue;
import com.transferwise.paymentrequest.interfaces.PaginatedPaymentRequestList;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.Optional;
import java.util.UUID;

@RequiredArgsConstructor
public class CachedPaymentRequestsClient implements PaymentRequestsClient {

    private final PaymentRequestsClient paymentRequestsClient;

    @Cacheable("payment-request-client-fetch-linked-payment-request")
    @Override
    public Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequests(Long profileId, String linkedPaymentType, String linkedPaymentId) {
        return paymentRequestsClient.fetchLinkedPaymentRequests(profileId, linkedPaymentType, linkedPaymentId);
    }

    @Cacheable("payment-request-client-fetch-payer")
    @Override
    public Optional<PayerValue> fetchPayer(Long profileId, UUID payerId) {
        return paymentRequestsClient.fetchPayer(profileId, payerId);
    }
}
