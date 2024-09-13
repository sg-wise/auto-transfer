package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.consumers.DepositIssueFoundEventConsumer;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class DepositIssueEventHandlingConfiguration {

	@Bean
	public KafkaMessageToTaskConverter<?> depositIssueToTaskConverter() {
		return new DepositIssueFoundEventConsumer().getMessageToTaskConverter();
	}
}
