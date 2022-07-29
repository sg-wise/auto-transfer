package com.transferwise.autotransfer.client.paymentrequest;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.Optional;

@RequiredArgsConstructor
public class CachedPaymentRequestClient implements PaymentRequestClient {

	private final PaymentRequestClient paymentRequestClient;

	@Cacheable("payment-request-client-fetch-linked-payment-request")
	@Override
	public Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequestsByStatus(String linkedPaymentType, String linkedPaymentId, Status status) {
		return paymentRequestClient.fetchLinkedPaymentRequestsByStatus(linkedPaymentType, linkedPaymentId, status);
	}

	@Cacheable("payment-request-client-fetch-payer")
	@Override
	public Optional<PayerValue> fetchPayer(String payerId) {
		return paymentRequestClient.fetchPayer(payerId);
	}
}
