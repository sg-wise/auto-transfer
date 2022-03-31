package com.transferwise.autotransfer.client.payin;

import com.transferwise.payin.interfaces.PartnerPaymentInfo;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;

import java.util.Optional;

public interface PayinServiceClient {

	Optional<PaymentAttemptResponse> makePayment(Long transfer);

	PartnerPaymentInfo markReceived(Long transferId, Long bankAccountId);
}
