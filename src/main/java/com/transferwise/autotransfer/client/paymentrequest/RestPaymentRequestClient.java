package com.transferwise.autotransfer.client.paymentrequest;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

@Component
@Qualifier("non-cached")
@RequiredArgsConstructor
public class RestPaymentRequestClient implements PaymentRequestClient {

	@Qualifier("paymentRequestRestTemplate")
	private final RestTemplate restTemplate;

	private static final String FETCH_PAYMENT_REQUESTS_BY_STATUS = "/v1/acquiring/payment-requests?linkedPaymentType={linkedPaymentType}&linkedPaymentId={linkedPaymentId}&status={status}";
	private static final String FETCH_PAYER = "/v1/acquiring/payers/{payerId}";

	@Override
	public Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequestsByStatus(String linkedPaymentType, String linkedPaymentId, Status status) {
		try {
			var result = restTemplate.getForObject(FETCH_PAYMENT_REQUESTS_BY_STATUS,
			                                       PaginatedPaymentRequestList.class,
			                                       linkedPaymentType,
			                                       linkedPaymentId,
			                                       status.name()
			                                      );
			return Optional.ofNullable(result);
		} catch (HttpClientErrorException ex) {
			if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
				return Optional.empty();
			}
			throw ex;
		}
	}

	@Override
	public Optional<PayerValue> fetchPayer(String payerId) {
		try {
			var result = restTemplate.getForObject(FETCH_PAYER,
					PayerValue.class,
					payerId
			);
			return Optional.ofNullable(result);
		} catch (HttpClientErrorException ex) {
			if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
				return Optional.empty();
			}
			throw ex;
		}
	}
}
