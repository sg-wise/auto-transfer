package com.transferwise.autotransfer.client.accountdetails;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.default_account.DefaultAccountParams;

import java.util.Optional;

public interface AccountDetailsClient {
	Account createAccount(Account account);

	Account getAccount(long accountId);

	Optional<Account> getDefaultAccount(DefaultAccountParams defaultAccountRequest);
}
