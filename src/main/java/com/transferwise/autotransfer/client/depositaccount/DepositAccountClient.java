package com.transferwise.autotransfer.client.depositaccount;

import com.transferwise.deposit.api.vo.DepositAccount;
import com.transferwise.fx.payment.SiteCurrency;
import java.util.List;

public interface DepositAccountClient {

    List<DepositAccount> getActiveBankDetailsForProfile(Long profileId, SiteCurrency currency);

    boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency);

    void activateAccount(Long profileId, Long accountId);

    List<DepositAccount> getAccounts(long profileId);
}
