package com.transferwise.autotransfer.client.paymentrequest;

import com.transferwise.payer.interfaces.PayerValue;
import com.transferwise.paymentrequest.interfaces.PaginatedPaymentRequestList;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRequestsClient {

    Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequests(Long profileId, String linkedPaymentType, String linkedPaymentId);

    Optional<PayerValue> fetchPayer(Long profileId, UUID payerId);
}
