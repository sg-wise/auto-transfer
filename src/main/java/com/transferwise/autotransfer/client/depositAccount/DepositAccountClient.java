package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.deposit.api.vo.DepositAccount;

import java.util.List;

public interface DepositAccountClient {
    public List<DepositAccount> getBalanceDepositAccounts(Long profileId);
}
