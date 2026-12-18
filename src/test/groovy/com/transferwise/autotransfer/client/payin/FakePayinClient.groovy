package com.transferwise.autotransfer.client.payin

import com.transferwise.payin.interfaces.attempt.AttemptType
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.payin.interfaces.attempt.ResponseStatus
import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest

class FakePayinClient implements PayinServiceClient {

	@Override
	Optional<PaymentAttemptResponse> makePayment(BalanceFundingRequest request) {
		return Optional.of(PaymentAttemptResponse.builder()
				.type(AttemptType.BALANCE)
				.status(ResponseStatus.COMPLETED)
				.errorCode(null)
				.build())
	}

    @Override
    void processBalancePayin(BalanceFundingRequest request) {
        // The fake accepts Balance payins without calling Payin Service.
    }

    @Override
    Void processReservedBalancePayin(Long profileId, ReservedBalancePayinRequest request) {
        return null
    }

    @Override
    Optional<String> getSenderName(Long transferId) {
        return Optional.empty()
    }
}
