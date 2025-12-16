package com.transferwise.autotransfer.infrastructure.pipeline;

public class UnknownBrlBankAccountIdException extends RuntimeException
{
    public UnknownBrlBankAccountIdException(Long bankAccountId) {
        super(String.format("Unknown BRL bank account ID %s. Please update set.", bankAccountId));
    }
}
