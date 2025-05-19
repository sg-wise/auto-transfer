package com.transferwise.autotransfer.client.payin;

import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;

import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest;
import java.util.Optional;

public interface PayinServiceClient {
	Optional<PaymentAttemptResponse> makePayment(Long transfer);
    Void processReservedBalancePayin(Long profileId, ReservedBalancePayinRequest request);
}
