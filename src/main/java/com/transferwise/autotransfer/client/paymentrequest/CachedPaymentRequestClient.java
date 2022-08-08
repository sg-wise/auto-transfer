package com.transferwise.autotransfer.client.paymentrequest;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.Optional;

@RequiredArgsConstructor
public class CachedPaymentRequestClient implements PaymentRequestClient {

	private final PaymentRequestClient paymentRequestClient;

	@Cacheable("payment-request-client-fetch-linked-payment-request")
	@Override
	public Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequests(String linkedPaymentType, String linkedPaymentId) {
		return paymentRequestClient.fetchLinkedPaymentRequests(linkedPaymentType, linkedPaymentId);
	}

	@Cacheable("payment-request-client-fetch-payer")
	@Override
	public Optional<PayerValue> fetchPayer(String payerId) {
		return paymentRequestClient.fetchPayer(payerId);
	}
}
