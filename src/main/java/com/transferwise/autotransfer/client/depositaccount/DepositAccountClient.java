package com.transferwise.autotransfer.client.depositaccount;

import com.transferwise.deposit.api.vo.AccountSettlementType;
import com.transferwise.deposit.api.vo.DepositAccount;
import com.transferwise.fx.payment.SiteCurrency;
import java.util.List;

public interface DepositAccountClient {
    boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency);

    List<DepositAccount> getActiveDepositAccounts(Long profileId, SiteCurrency currency, AccountSettlementType settlementType);

    void activateAccount(Long profileId, Long accountId);

    List<DepositAccount> getAccounts(long profileId);
}
