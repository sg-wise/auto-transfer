package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.consumers.BankDetailsPaymentStateChangeEventConsumer;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class BankDetailsPaymentStateChangeEventHandlingConfiguration {

	@Bean
	public KafkaMessageToTaskConverter<?> bankTransactionIssueEventToTask() {
		return new BankDetailsPaymentStateChangeEventConsumer().getMessageToTaskConverter();
	}

}
