package com.transferwise.autotransfer.client.balance;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.benmanes.caffeine.cache.Ticker;
import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.balance.api.vo.BalanceCurrencyValue;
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

	private static final long BALANCE_CALLS_UPDATE_INTERVAL = 360000L;

	@Value("${transferwise.balance.baseUri:http://balance-service}")
	private String balanceBaseUri;

	private FeignBalanceClient feignBalanceClient;

	private final LoadingCache<Integer, List<Country>> autoTransferCountryCache;
	private final LoadingCache<Integer, List<SiteCurrency>> bankDetailsBalanceCurrencyCache;

	@Autowired
	public CachingRestBalanceClient(FeignBalanceClient feignBalanceClient) {
		this.feignBalanceClient = feignBalanceClient;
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
			EligibilityResponse enabledCountries = feignBalanceClient.getEligibilityForCountry("RECEIVE_ONLY"); // TODO: this will be new call
			return null;
		} catch (Exception e) {
			log.info("Balance Service call failed: {}", e.getMessage());
			throw e;
		}
	}


	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	@Override
	public List<SiteCurrency> getBankDetailsEnabledCurrencies(){
		try {
			List<BalanceCurrencyValue> enabledCurrencies = feignBalanceClient.enabledCurrencies(0L); // TODO: new call to get currency permissions by country
			return null;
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
