package com.transferwise.autotransfer.client.paymentrequest;

import com.transferwise.payer.interfaces.PayerValue;
import com.transferwise.paymentrequest.client.PaymentRequestClient;
import com.transferwise.paymentrequest.interfaces.PaginatedPaymentRequestList;
import com.transferwise.paymentrequest.interfaces.query.PaymentRequestQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@Qualifier("non-cached")
@RequiredArgsConstructor
public class RestPaymentRequestsClient implements PaymentRequestsClient {
    private final PaymentRequestClient paymentRequestClient;

    @Override
    public Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequests(Long profileId, String linkedPaymentType, String linkedPaymentId) {
        var command = PaymentRequestQuery.builder()
            .linkedPaymentId(linkedPaymentId).linkedPaymentType(linkedPaymentType).build();
        return paymentRequestClient.fetchPaymentRequests(profileId, command).blockOptional();
    }

    @Override
    public Optional<PayerValue> fetchPayer(Long profileId, UUID payerId) {
        return paymentRequestClient.fetchPayer(profileId, payerId).blockOptional();
    }
}
