package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.autotransfer.client.ClientException;

public class DepositAccountClientException extends ClientException {

    private static final String CLIENT_NAME = "DEPOSIT_ACCOUNT_CLIENT";

    DepositAccountClientException(Exception e) {
        super(e);
        this.clientName = CLIENT_NAME;
        this.originatorException = e;
    }
}
