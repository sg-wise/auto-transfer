package com.transferwise.autotransfer.client.balance;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.benmanes.caffeine.cache.Ticker;
import com.transferwise.autotransfer.config.security.ClientErrorException;
import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.common.domain.Country;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;


@AllArgsConstructor
@Slf4j
@Component
public class CachingRestBalanceClient implements BalanceClient {

	private static final long BALANCE_CALLS_UPDATE_INTERVAL = 360000L;

	@Value("${transferwise.balance.baseUri:http://balance}")
	private String balanceBaseUri;

	@Autowired
	private FeignBalanceClient feignBalanceClient;

	private final LoadingCache<Integer, List<Country>> receiveOnlyCountryCache;

	@Autowired
	public CachingRestBalanceClient(FeignBalanceClient feignBalanceClient) {
		this.feignBalanceClient = feignBalanceClient;
		this.receiveOnlyCountryCache = Caffeine.newBuilder()
				.maximumSize(1)
				.ticker(Ticker.systemTicker())
				.refreshAfterWrite(BALANCE_CALLS_UPDATE_INTERVAL, TimeUnit.MILLISECONDS)
				.build(id -> loadCountries());

	}

	@Scheduled(initialDelay = 0, fixedRate = BALANCE_CALLS_UPDATE_INTERVAL)
	void refresh() {
		receiveOnlyCountryCache.get(0);
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	public List<Country> getAutoTransferEnabledCountries(){
		try {
			return Arrays.stream(Country.values()).filter((Country c) ->
					getEligibilityForCountry(c).isEligible()).collect(Collectors.toList()); // Add recieve only type check here

		} catch (ClientErrorException e) {
			throw new BalanceClientException(e, e.status());
		}
	}

	@Override
	public boolean isReceiveOnlyCountry(Country country) {
		return receiveOnlyCountryCache.get(0).contains(country);
	}

	@Override
	public EligibilityResponse getEligibilityForCountry(Country country) {
		return feignBalanceClient.getEligibilityForCountry(country.countryISO2code());
	}

	private List<Country> loadCountries() {
		log.info("Fetching Auto Transfer enabled countries from Balance service");
		return getAutoTransferEnabledCountries();
	}

}
