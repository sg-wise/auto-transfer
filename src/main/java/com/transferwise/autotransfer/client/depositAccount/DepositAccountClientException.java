package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.autotransfer.client.ClientException;

public class DepositAccountClientException extends ClientException {
    private static String CLIENT_NAME = "DEPOSIT_ACCOUNT_CLIENT";

    public DepositAccountClientException(Exception e) {
        this.clientName = CLIENT_NAME;
        this.e = e;
    }
}
