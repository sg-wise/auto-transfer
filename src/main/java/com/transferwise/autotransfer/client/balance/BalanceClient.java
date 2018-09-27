package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.common.domain.Country;

public interface BalanceClient {
	boolean isReceiveOnlyCountry(Country country);
	EligibilityResponse getEligibilityForCountry(Country country);
}
