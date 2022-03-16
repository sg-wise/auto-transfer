package com.transferwise.autotransfer.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.flywaydb.core.Flyway;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

@Configuration
public class CacheConfiguration {

	@Bean
	public CacheManager cacheManager(Ticker ticker) {
		SimpleCacheManager manager = new SimpleCacheManager();
		manager.setCaches(Arrays.asList(
				buildCache("profile", ticker, 20, 10000),
				buildCache("balance", ticker, 60, 1000)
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
