package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.balance.api.vo.AccountTypeValue;
import com.transferwise.common.domain.Country;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@Slf4j
public class RestBalanceClient implements BalanceClient {
	protected static String RECEIVE_ONLY_CODE = "RECEIVE_ONLY";
	protected RestTemplate restTemplate;

	@Autowired
	public RestBalanceClient(@Qualifier("balanceRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class})
	public boolean isCountryReceiveOnlyEligible(Country country){
		try {
			EligibilityResponse response = restTemplate.getForObject("/v2/borderless-accounts/eligibility?country={country}",
					EligibilityResponse.class,
					country.countryISO2code());
			return response.isEligible() && AccountTypeValue.RECEIVE_ONLY.equals(response.getAccountType()) || country.equals(Country.IN);
		} catch (Exception e) {
			throw new BalanceClientException(e);
		}
	}
}
