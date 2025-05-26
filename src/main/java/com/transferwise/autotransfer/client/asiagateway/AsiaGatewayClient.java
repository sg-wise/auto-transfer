package com.transferwise.autotransfer.client.asiagateway;

public interface AsiaGatewayClient {
    // Returns the excess money account when it exists. Returns null otherwise.
    ExcessMoneyAccountModel getExcessMoneyAccount(Long profileId);
    void deleteExcessMoneyAccount(Long profileId);
}
