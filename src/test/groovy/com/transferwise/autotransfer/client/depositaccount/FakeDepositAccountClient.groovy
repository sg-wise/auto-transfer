package com.transferwise.autotransfer.client.depositaccount

import com.transferwise.deposit.api.vo.AccountSettlementType
import com.transferwise.deposit.api.vo.DepositAccount
import com.transferwise.fx.payment.SiteCurrency

class FakeDepositAccountClient implements DepositAccountClient {

    @Override
    boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency) {
        return true
    }

    @Override
    List<DepositAccount> getActiveDepositAccounts(Long profileId, SiteCurrency currency, AccountSettlementType settlementType) {
        return null
    }

    @Override
    void activateAccount(Long profileId, Long accountId) {

    }

    @Override
    List<DepositAccount> getAccounts(long profileId) {
        return []
    }
}
