package com.transferwise.autotransfer.infrastructure.pipeline.holdlimitexceeded;

public class TransferSetupFailedException extends RuntimeException {
    public TransferSetupFailedException(String message) {
        super(message);
    }
}
