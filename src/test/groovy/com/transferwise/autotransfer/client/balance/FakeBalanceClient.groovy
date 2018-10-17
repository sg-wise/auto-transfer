package com.transferwise.autotransfer.client.balance;

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.common.domain.Country

class FakeBalanceClient implements BalanceClient {

	@Override
	boolean isCountryReceiveOnlyEligible(Country country) {
		if(Country.IN == country) {
			return true
		}
		return false
	}
}
