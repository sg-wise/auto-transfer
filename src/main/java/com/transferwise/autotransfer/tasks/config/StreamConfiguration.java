package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.tasks.DepositEventConsumer;
import com.transferwise.autotransfer.tasks.DepositEventTaskIdentifier;
import com.transferwise.autotransfer.tasks.DepositIssueFoundEventConsumer;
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
    DepositEventTaskIdentifier depositEventTaskIdentifier;

	@Bean
	public KafkaMessageToTaskConverter depositMesageToTaskConverter() {
		return new DepositEventConsumer(depositEventTaskIdentifier).getMessageToTaskConverter();
	}

	@Bean
	public KafkaMessageToTaskConverter depositIssueToTaskConverter() {
		return new DepositIssueFoundEventConsumer().getMessageToTaskConverter();
	}
}
