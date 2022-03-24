package com.transferwise.autotransfer.client.accountDetails;

import com.transferwise.account.interfaces.v2.Account;

import java.util.Optional;

public class FakeAccountDetailsClient implements AccountDetailsClient {

	@Override
	public Account createAccount(Account account) {
		return new Account();
	}

	@Override
	public Account getAccount(long accountId) {
		return new Account();
	}

	@Override
	public Optional<Account> getDefaultAccount(DefaultAccountRequest defaultAccountRequest) {
		return Optional.empty();
	}
}
