package com.transferwise.autotransfer.client.account_details;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.common.domain.Country;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

@Component
@Slf4j
public class AccountDetailsClient {

/*	private static final String V2_GET_ACCOUNT_URI_TEMPLATE = "/v2/accounts/{accountId}";

	@Value("${transferwise.ads.baseUri:http://account-details}")
	private String adsBaseUri;

	private RestTemplate restTemplate;

	@Autowired
	public AccountDetailsClient(@Qualifier("adsRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	public Optional<Account> findById(Long id){
		try {
			String url = String.format("%s%s", adsBaseUri, V2_GET_ACCOUNT_URI_TEMPLATE);
			Account account = restTemplate.getForObject(url, Account.class, String.valueOf(id.longValue()));
			return Optional.ofNullable(account);
		} catch (Exception e) {
			log.info("Account Details Service call failed: {}", e.getMessage());
			throw e;
		}
	} */

}
