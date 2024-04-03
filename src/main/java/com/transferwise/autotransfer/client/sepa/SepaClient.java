package com.transferwise.autotransfer.client.sepa;

public interface SepaClient {

    boolean isAutomaticReturn(Long bankTransactionId);
}
