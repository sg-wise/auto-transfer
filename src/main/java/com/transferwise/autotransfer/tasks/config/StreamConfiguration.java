package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient;
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient;
import com.transferwise.autotransfer.tasks.DepositEventConsumer;
import com.transferwise.autotransfer.tasks.DepositEventPrecondition;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StreamConfiguration {

	@Autowired
	CachedRestBalanceClient balanceClient;
	@Autowired
	CachedRestProfileClient profileClient;

	@Bean
	public KafkaMessageToTaskConverter depositMesageToTaskConverter() {
		return new DepositEventConsumer(depositEventPrecondition()).getMessageToTaskConverter();
	}

	@Bean
	DepositEventPrecondition depositEventPrecondition() {
		return new DepositEventPrecondition(balanceClient, profileClient);
	}
}
