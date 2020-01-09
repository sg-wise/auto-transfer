package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient;
import com.transferwise.autotransfer.client.balance.RestBalanceClient;
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.profile.RestProfileClient;
import com.transferwise.autotransfer.client.transfer.FeignTransferClient;
import com.transferwise.autotransfer.client.transfer.RestTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.service.messaging.notification.SlackProperties;
import com.transferwise.common.mapper.JsonConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
@EnableConfigurationProperties(SlackProperties.class)
public class ServiceConfiguration {
	@Autowired
	@Qualifier("balanceRestTemplate")
	RestTemplate balanceRestTemplate;

	@Autowired
	@Qualifier("profileRestTemplate")
	RestTemplate profileRestTemplate;

	@Autowired
	FeignTransferClient feignTransferClient;

	@Autowired
	JsonConverter jsonConverter;

//	@Bean
	public TransferClient createTransferClient() {
		return new RestTransferClient(feignTransferClient, jsonConverter);
	}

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

	@Bean
	public ExcessMoneyConditionService excessMoneyConditionService() { return new ExcessMoneyConditionService(cachedProfileClient()); }
}
