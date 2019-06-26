package com.transferwise.autotransfer.client.depositAccount;

import com.google.common.collect.Lists;
import com.transferwise.deposit.api.vo.DepositAccount;

import java.util.List;

public class FakeDepositAccountClient implements DepositAccountClient {
    public List<DepositAccount> getBalanceDepositAccounts(Long profileId) {
        return Lists.newArrayList();
    }
}
