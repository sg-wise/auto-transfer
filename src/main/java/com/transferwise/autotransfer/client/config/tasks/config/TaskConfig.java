package com.transferwise.autotransfer.client.config.tasks.config;

import com.transferwise.autotransfer.service.messaging.BalanceServiceChannels;
import com.transferwise.autotransfer.service.messaging.processor.AutoTransferProcessor;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.TaskHandlerAdapter;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static com.transferwise.autotransfer.service.messaging.BalanceServiceChannels.BALANCE_DEPOSIT_EVENT;

@Configuration
public class TaskConfig {

	@Autowired
	AutoTransferProcessor autoTransferProcessor;

	@Bean
	public ITaskHandler addDepositEventHandler(AutoTransferProcessor autoTransferProcessor) {
		return new TaskHandlerAdapter(type -> type.startsWith(BALANCE_DEPOSIT_EVENT), autoTransferProcessor)
				.setConcurrencyPolicy(new SimpleTaskConcurrencyPolicy(2))
				.setProcessingPolicy(new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(10)))
				.setRetryPolicy(new ExponentialTaskRetryPolicy()
						.setDelay(Duration.ofSeconds(10))
						.setMaxCount(10));
	}
}
