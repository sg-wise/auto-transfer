package com.transferwise.autotransfer.client.balance;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.benmanes.caffeine.cache.Ticker;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class CachingRestBalanceClient implements BalanceClient {
	private static final String BALANCE_COUNTRIES_URI_TEMPLATE = "TODO:"; // new endpoint that gets list of auto transfer enabled countries

	private static final String BALANCE_CURRENCIES_URI_TEMPLATE = "TODO:"; // new endpoint that gets list of currencies that are receive only


	private static final long BALANCE_CALLS_UPDATE_INTERVAL = 360000L;

	@Value("${transferwise.balance.baseUri:http://balance-service}")
	private String balanceBaseUri;

	private RestTemplate restTemplate;

	private final LoadingCache<Integer, List<Country>> autoTransferCountryCache;
	private final LoadingCache<Integer, List<SiteCurrency>> bankDetailsBalanceCurrencyCache;

	@Autowired
	CachingRestBalanceClient(@Qualifier("balanceRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
		this.autoTransferCountryCache = Caffeine.newBuilder()
				.maximumSize(1)
				.ticker(Ticker.systemTicker())
				.refreshAfterWrite(BALANCE_CALLS_UPDATE_INTERVAL, TimeUnit.MILLISECONDS)
				.build(id -> loadCountries());

		this.bankDetailsBalanceCurrencyCache = Caffeine.newBuilder()
				.maximumSize(1)
				.ticker(Ticker.systemTicker())
				.refreshAfterWrite(BALANCE_CALLS_UPDATE_INTERVAL, TimeUnit.MILLISECONDS)
				.build(id -> loadCurrencies());
	}

	public boolean isCountryEnabledForAutoTransfer(Country country) {
		return autoTransferCountryCache.get(0).contains(country);
	}

	public boolean isBalanceCurrencyWithBankDetails(Country country) {
		return autoTransferCountryCache.get(0).contains(country);
	}


	@Scheduled(initialDelay = 0, fixedRate = BALANCE_CALLS_UPDATE_INTERVAL)
	void refresh() {
		autoTransferCountryCache.get(0);
		bankDetailsBalanceCurrencyCache.get(0);
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	@Override
	public List<Country> getAutoTransferEnabledCountries(){
		try {
			String url = String.format("%s%s", balanceBaseUri, BALANCE_COUNTRIES_URI_TEMPLATE);
			List<Country> enabledCountries = restTemplate.getForObject(url, List.class);
			return enabledCountries;
		} catch (Exception e) {
			log.info("Balance Service call failed: {}", e.getMessage());
			throw e;
		}
	}


	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	@Override
	public List<SiteCurrency> getBankDetailsEnabledCurrencies(){
		try {
			String url = String.format("%s%s", balanceBaseUri, BALANCE_CURRENCIES_URI_TEMPLATE);
			List<SiteCurrency> enabledCurrencies = restTemplate.getForObject(url, List.class);
			return enabledCurrencies;
		} catch (Exception e) {
			log.info("Balance Service call failed: {}", e.getMessage());
			throw e;
		}
	}

	private List<Country> loadCountries() {
		log.info("Fetching Auto Transfer enabled countries from Balance service");
		return getAutoTransferEnabledCountries();
	}

	private List<SiteCurrency> loadCurrencies() {
		log.info("Fetching Bank Details enabled currencies from Balance service");
		return getBankDetailsEnabledCurrencies();
	}
}
