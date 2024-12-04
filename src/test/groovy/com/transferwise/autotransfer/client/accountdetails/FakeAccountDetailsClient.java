package com.transferwise.autotransfer.client.accountdetails;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.default_account.DefaultAccountParams;

import com.transferwise.account.interfaces.v2.parameters.EmptyAccount;
import java.util.Optional;

public class FakeAccountDetailsClient implements AccountDetailsClient {

	@Override
	public Account createAccount(Account account) {
		return new Account();
	}

    @Override
    public Account createEmptyAccount(EmptyAccount account) {
        return new Account();
    }

    @Override
	public Account getAccount(long accountId) {
		return new Account();
	}

	@Override
	public Optional<Account> getDefaultAccount(DefaultAccountParams defaultAccountRequest) {
		return Optional.empty();
	}
}
