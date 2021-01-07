package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.fx.payment.SiteCurrency;

public interface DepositAccountClient {

    boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency);
}
