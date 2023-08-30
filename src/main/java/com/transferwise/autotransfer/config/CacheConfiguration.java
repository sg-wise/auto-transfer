package com.transferwise.autotransfer.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;

@Configuration
public class CacheConfiguration {
	@Bean
	public CacheManager cacheManager(Ticker ticker) {
		SimpleCacheManager manager = new SimpleCacheManager();
		manager.setCaches(Arrays.asList(
				buildCache("profile", ticker, 20, 10000),
				buildCache("balance-client-get-profile-eligibility", ticker, 60, 1000),
				buildCache("balance-client-is-profile-receive-only", ticker, 60, 1000),
				buildCache("balance-client-get-active-account", ticker, 60, 1000),
				buildCache("payment-request-client-fetch-linked-payment-request", ticker, 5, 1000),
				buildCache("payment-request-client-fetch-payer", ticker, 5, 1000),
                buildCache("inr-orchestrator-verified-account", ticker, 60, 1000),
                buildCache("inr-orchestrator-payout-info", ticker, 60, 1000)
		));
		return manager;
	}

	public Cache buildCache(String name, Ticker ticker, int secondsToExpire, int size) {
		return new CaffeineCache(name, Caffeine.newBuilder()
				.expireAfterWrite(secondsToExpire, TimeUnit.SECONDS)
				.maximumSize(size)
				.ticker(ticker)
				.build());
	}

	@Bean
	Ticker ticker() {
		return Ticker.systemTicker();
	}
}
