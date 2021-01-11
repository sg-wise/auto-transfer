package com.transferwise.autotransfer.client.depositAccount

import com.transferwise.fx.payment.SiteCurrency

class FakeDepositAccountClient implements DepositAccountClient {

    @Override
    boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency) {
        return true;
    }
}
