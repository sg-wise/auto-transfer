package com.transferwise.autotransfer.client.payin

import com.transferwise.payin.interfaces.PartnerPaymentInfo
import com.transferwise.payin.interfaces.attempt.AttemptType
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.payin.interfaces.attempt.ResponseStatus

class FakePayinClient implements PayinServiceClient {

	@Override
	Optional<PaymentAttemptResponse> makePayment(Long transferId) {
		return Optional.of(PaymentAttemptResponse.builder()
				.type(AttemptType.BALANCE)
				.status(ResponseStatus.COMPLETED)
				.errorCode(null)
				.build())
	}

	@Override
	PartnerPaymentInfo markReceived(Long transferId, Long bankAccountId) {
		return new PartnerPaymentInfo()
	}
}
