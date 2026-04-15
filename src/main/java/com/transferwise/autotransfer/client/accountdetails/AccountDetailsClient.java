package com.transferwise.autotransfer.client.accountdetails;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.default_account.DefaultAccountParams;
import com.transferwise.account.interfaces.v2.parameters.EmptyAccount;
import com.transferwise.account.interfaces.v2.parameters.create.CreateAccountRequestConfiguration;
import java.util.Optional;
import javax.annotation.Nullable;

public interface AccountDetailsClient {
	Account createAccount(Account account);

    Account createAccount(Account account, @Nullable CreateAccountRequestConfiguration config);

    Account createEmptyAccount(EmptyAccount account);

	Account getAccount(long accountId);

	Optional<Account> getDefaultAccount(DefaultAccountParams defaultAccountRequest);
}
