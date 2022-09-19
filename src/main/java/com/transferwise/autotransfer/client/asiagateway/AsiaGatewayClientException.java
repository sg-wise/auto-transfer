package com.transferwise.autotransfer.client.asiagateway;

import com.transferwise.autotransfer.client.ClientException;

public class AsiaGatewayClientException extends ClientException {
  private static String CLIENT_NAME = "ASIA_GATEWAY_CLIENT";

    public AsiaGatewayClientException(Throwable e) {
        super(e);
        this.clientName = CLIENT_NAME;
        this.originatorException = e;
    }
}