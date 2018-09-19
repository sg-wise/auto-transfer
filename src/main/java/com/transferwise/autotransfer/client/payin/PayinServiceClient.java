package com.transferwise.autotransfer.client.payin;

import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;

import java.util.Optional;

public interface PayinServiceClient {
	public Optional<PaymentAttemptResponse> makePayment(Long transferId);
}
