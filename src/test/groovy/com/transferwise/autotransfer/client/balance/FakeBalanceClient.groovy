package com.transferwise.autotransfer.client.balance

import com.transferwise.balance.api.response.AccountResponse

import static java.util.Optional.empty

class FakeBalanceClient implements BalanceClient {

	@Override
	boolean isProfileReceiveOnlyEligible(Long profileId) {
		return true;
	}

	@Override
	Optional<AccountResponse> getActiveAccount(Long profileId) {
		return empty();
	}

	@Override
	Optional<AccountResponse> getAccount(Long profileId) {
		return empty();
	}
}
