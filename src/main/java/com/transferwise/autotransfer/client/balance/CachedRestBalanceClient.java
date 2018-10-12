package com.transferwise.autotransfer.client.balance;

import com.transferwise.common.domain.Country;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.web.client.RestTemplate;

public class CachedRestBalanceClient extends RestBalanceClient {

	public CachedRestBalanceClient(RestTemplate restTemplate) {
		super(restTemplate);
	}

	@Cacheable("balance")
	public boolean isCountryReceiveOnlyEligible(Country country) {
		return super.isCountryReceiveOnlyEligible(country);
	}
}
