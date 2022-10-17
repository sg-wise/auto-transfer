package com.transferwise.autotransfer.infrastructure.pipeline;

public class DeactivationFailedException extends RuntimeException {
    public DeactivationFailedException(String reason) {
        super(reason);
    }
}
