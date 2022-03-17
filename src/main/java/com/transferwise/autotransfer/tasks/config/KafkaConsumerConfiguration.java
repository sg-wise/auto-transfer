package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.DepositEventConsumer;
import com.transferwise.autotransfer.tasks.DepositEventTaskIdentifier;
import com.transferwise.autotransfer.tasks.DepositIssueFoundEventConsumer;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class KafkaConsumerConfiguration {

	@Bean
	public KafkaMessageToTaskConverter<?> depositMesageToTaskConverter(DepositEventTaskIdentifier depositEventTaskIdentifier) {
		return new DepositEventConsumer(depositEventTaskIdentifier).getMessageToTaskConverter();
	}

	@Bean
	public KafkaMessageToTaskConverter<?> depositIssueToTaskConverter() {
		return new DepositIssueFoundEventConsumer().getMessageToTaskConverter();
	}
}
