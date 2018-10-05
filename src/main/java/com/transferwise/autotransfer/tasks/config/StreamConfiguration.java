package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.DepositEventConsumer;
import com.transferwise.autotransfer.tasks.DepositEventPrecondition;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StreamConfiguration {

	@Bean
	public KafkaMessageToTaskConverter depositMesageToTaskConverter() {
		return new DepositEventConsumer(depositEventPrecondition()).getMessageToTaskConverter();
	}


	@Bean
	DepositEventPrecondition depositEventPrecondition() {
		return new DepositEventPrecondition();
	}
}
