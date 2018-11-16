package com.transferwise.autotransfer.client.balance

class FakeBalanceClient implements BalanceClient {

	@Override
	boolean isProfileReceiveOnlyEligible(Long profileId) {
		return true;
	}
}
