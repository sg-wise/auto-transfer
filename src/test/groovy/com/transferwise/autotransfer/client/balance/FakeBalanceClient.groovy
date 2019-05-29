package com.transferwise.autotransfer.client.balance

import com.transferwise.balance.api.response.AccountResponse

class FakeBalanceClient implements BalanceClient {

	@Override
	boolean isProfileReceiveOnlyEligible(Long profileId) {
		return true;
	}

	@Override
	List<AccountResponse> getAccountsByProfileId(Long profileId) {
		return Collections.emptyList()
	}
}
