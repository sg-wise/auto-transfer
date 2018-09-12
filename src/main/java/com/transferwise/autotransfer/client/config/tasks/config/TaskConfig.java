package com.transferwise.autotransfer.client.config.tasks.config;

import com.transferwise.autotransfer.service.messaging.BalanceServiceChannels;
import com.transferwise.autotransfer.service.messaging.processor.AutoTransferProcessor;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.TaskHandlerAdapter;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class TaskConfig {

	@Autowired
	AutoTransferProcessor autoTransferProcessor;


	@Bean
	public ITaskHandler addUserOnboardingTaskHandler(AutoTransferProcessor autoTransferProcessor) {
		return new TaskHandlerAdapter(type -> type.startsWith(BalanceServiceChannels.TaskType.DEPOSIT_TRANSACTION.name()), autoTransferProcessor)
				.setConcurrencyPolicy(new SimpleTaskConcurrencyPolicy(30))
				.setProcessingPolicy(new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(10)))
				.setRetryPolicy(new ExponentialTaskRetryPolicy()
						.setDelay(Duration.ofSeconds(2))
						.setMaxCount(10));
	}
}
