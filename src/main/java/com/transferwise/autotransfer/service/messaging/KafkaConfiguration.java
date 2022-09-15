package com.transferwise.autotransfer.service.messaging;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.support.LoggingProducerListener;
import org.springframework.kafka.support.ProducerListener;

@EnableKafka
@Configuration
public class KafkaConfiguration {

	@Bean
	public ProducerListener<Object, Object> kafkaProducerListener() {
		// The default ProducerListener is a LoggingProducerListener that logs message content on producing failures.
		// This can leak PII data, so let's make sure that message content is not included in the logs.
		// NOTE: Ideally, spring kafka should not be used, but it is used in some tests. All code must use TW-TKMS instead.
		LoggingProducerListener<Object, Object> producerListener = new LoggingProducerListener<>();
		producerListener.setIncludeContents(false);
		return producerListener;
	}
}
