package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

public class TransferSetupFailedException extends RuntimeException {
    public TransferSetupFailedException(String message) {
        super(message);
    }
}
