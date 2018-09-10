package com.transferwise.autotransfer.client.balance;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.common.domain.Country;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.metrics.stats.Count;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
public class CachingRestBalanceClient implements BalanceClient {
	private static final String BALANCE_URI_TEMPLATE = "TODO:";

	@Value("${transferwise.ads.baseUri:http://balance-service}")
	private String balanceBaseUri;

	private RestTemplate restTemplate;

	@Autowired
	public CachingRestBalanceClient(@Qualifier("balanceRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Cacheable(value = "autoTransferEnabledCurrencies", unless = "#result.isEmpty()")
	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	public List<Country> getAutoTransferEnabledCountries(){
		try {
			String url = String.format("%s%s", balanceBaseUri, BALANCE_URI_TEMPLATE);
			List<Country> enabledCountries = restTemplate.getForObject(url, List.class);
			return enabledCountries;
		} catch (Exception e) {
			log.info("Account Details Service call failed: {}", e.getMessage());
			throw e;
		}
	}
}
