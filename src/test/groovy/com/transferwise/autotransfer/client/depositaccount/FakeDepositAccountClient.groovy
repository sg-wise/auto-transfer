package com.transferwise.autotransfer.client.depositaccount

import com.transferwise.deposit.api.vo.DepositAccount
import com.transferwise.fx.payment.SiteCurrency

class FakeDepositAccountClient implements DepositAccountClient {

    @Override
    List<DepositAccount> getActiveBankDetailsForProfile(Long profileId, SiteCurrency currency) {
        return [];
    }

    @Override
    boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency) {
        return true;
    }
}
