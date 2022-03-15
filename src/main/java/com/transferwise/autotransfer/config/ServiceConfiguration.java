package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient;
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ServiceConfiguration {

	@Autowired
	@Qualifier("non-cached")
	private ProfileClient profileClient;

	@Autowired
	@Qualifier("non-cached")
	private BalanceClient balanceClient;

	@Bean
	@Qualifier("cached")
	public BalanceClient cachedBalanceClient() {
		return new CachedRestBalanceClient(balanceClient);
	}

	@Bean
	@Qualifier("cached")
	public ProfileClient cachedProfileClient() {
		return new CachedRestProfileClient(profileClient);
	}
}
