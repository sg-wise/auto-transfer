package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.tasks.DepositEventConsumer;
import com.transferwise.autotransfer.tasks.DepositEventPrecondition;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StreamConfiguration {

	@Autowired
	@Qualifier("cached")
	BalanceClient balanceClient;
	@Autowired
	@Qualifier("cached")
	ProfileClient profileClient;

	@Bean
	public KafkaMessageToTaskConverter depositMesageToTaskConverter() {
		return new DepositEventConsumer(depositEventPrecondition()).getMessageToTaskConverter();
	}

	@Bean
	DepositEventPrecondition depositEventPrecondition() {
		return new DepositEventPrecondition(balanceClient, profileClient);
	}
}
