package com.transferwise.autotransfer.client.accountDetails;

import com.transferwise.account.interfaces.v2.Account;

public interface AccountDetailsClient {
	Account createAccount(Account account);
	Account getAccount(long accountId);
}
