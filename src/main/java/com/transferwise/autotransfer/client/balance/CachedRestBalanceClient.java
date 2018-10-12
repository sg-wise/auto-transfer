package com.transferwise.autotransfer.client.balance;

import com.transferwise.common.domain.Country;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@Slf4j
public class CachedRestBalanceClient extends RestBalanceClient {

	public CachedRestBalanceClient(@Qualifier("balanceRestTemplate") RestTemplate restTemplate) {
		super(restTemplate);
	}

	@Cacheable("balance")
	public boolean isCountryReceiveOnlyEligible(Country country) {
		return super.isCountryReceiveOnlyEligible(country);
	}
}
