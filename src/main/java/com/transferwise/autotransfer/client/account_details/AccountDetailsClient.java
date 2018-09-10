package com.transferwise.autotransfer.client.account_details;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.common.domain.Country;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

@Component
@Slf4j
public class AccountDetailsClient {

	private RestTemplate restTemplate;

	@Autowired
	public AccountDetailsClient(@Qualifier("adsRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class})
	public Optional<Account[]> findByProfileAndCurrency(Long id, Country country){
		try {
			Account[] accounts = restTemplate.getForObject("/v2/profiles/{profileId}/accounts?currency={currencyCode}",
					Account[].class,
					String.valueOf(id.longValue()), country.currencyCode());
			return Optional.ofNullable(accounts);
		} catch (Exception e) {
			log.info("Account Details Service call failed: {}", e.getMessage());
			throw e;
		}
	}
}
