package com.transferwise.autotransfer.infrastructure.pipeline;

public class PaymentOptionNotFoundException extends RuntimeException {
    public PaymentOptionNotFoundException(String message) {
        super(message);
    }
}

