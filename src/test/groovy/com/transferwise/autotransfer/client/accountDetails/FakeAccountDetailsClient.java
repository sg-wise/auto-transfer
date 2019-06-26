package com.transferwise.autotransfer.client.accountDetails;

import com.transferwise.account.interfaces.v2.Account;

public class FakeAccountDetailsClient implements AccountDetailsClient {

	@Override
	public Account createAccount(Account account) {
		return new Account();
	}

	@Override
	public Account getAccount(long accountId) {
		return new Account();
	}
}
