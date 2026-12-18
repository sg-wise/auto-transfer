package com.transferwise.autotransfer.client.payin;

import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;

import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest;
import java.util.Optional;

public interface PayinServiceClient {
	Optional<PaymentAttemptResponse> makePayment(BalanceFundingRequest request);
    void processBalancePayin(BalanceFundingRequest request);
    Void processReservedBalancePayin(Long profileId, ReservedBalancePayinRequest request);

    /**
     * Returns the first sender name recorded on the transfer's completed payins.
     */
    Optional<String> getSenderName(Long transferId);
}
