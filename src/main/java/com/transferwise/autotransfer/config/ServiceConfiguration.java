package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.balance.*;
import com.transferwise.autotransfer.client.profile.*;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class ServiceConfiguration {
	@Autowired
	@Qualifier("balanceRestTemplate")
	RestTemplate balanceRestTemplate;

	@Autowired
	@Qualifier("profileRestTemplate")
	RestTemplate profileRestTemplate;

	@Bean
	@Qualifier("cached")
	public BalanceClient cachedBalanceClient() {
		return new CachedRestBalanceClient(balanceRestTemplate);
	}

	@Bean
	@Qualifier("non-cached")
	public BalanceClient restbalanceClient() {
		return new RestBalanceClient(balanceRestTemplate);
	}

	@Bean
	@Qualifier("cached")
	public ProfileClient cachedProfileClient() {
		return new CachedRestProfileClient(profileRestTemplate);
	}

	@Bean
	@Qualifier("non-cached")
	public ProfileClient restProfileClient() {
		return new RestProfileClient(profileRestTemplate);
	}
}
