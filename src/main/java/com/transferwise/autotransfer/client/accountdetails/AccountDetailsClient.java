package com.transferwise.autotransfer.client.accountdetails;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.fx.payment.SiteCurrency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Optional;

public interface AccountDetailsClient {
	Account createAccount(Account account);

	Account getAccount(long accountId);

	Optional<Account> getDefaultAccount(DefaultAccountRequest defaultAccountRequest);

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	class DefaultAccountRequest {
		private Long userId;
		private SiteCurrency currency;
	}
}
