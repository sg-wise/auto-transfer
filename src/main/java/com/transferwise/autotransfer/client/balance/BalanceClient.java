package com.transferwise.autotransfer.client.balance;

import com.transferwise.common.domain.Country;

public interface BalanceClient {
	boolean isCountryReceiveOnlyEligible(Country country);
}
