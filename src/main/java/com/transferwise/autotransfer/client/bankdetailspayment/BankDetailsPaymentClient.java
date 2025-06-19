package com.transferwise.autotransfer.client.bankdetailspayment;

import com.transferwise.bankdetails.payment.api.dto.PaymentReturn;

import java.util.Optional;

public interface BankDetailsPaymentClient {
    Optional<PaymentReturn> createPaymentReturn(String paymentId, Long profileId);
}
