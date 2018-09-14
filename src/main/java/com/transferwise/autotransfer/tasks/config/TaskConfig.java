package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.handler.DepositTaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TaskConfig {
/*
	public ITaskHandler addUserOnboardingTaskHandler(AutoTransferProcessor autoTransferProcessor) {
		return new TaskHandlerAdapter(type -> type.equalsIgnoreCase(TaskType.DEPOSIT_TRANSACTION.name()), autoTransferProcessor)
				.setConcurrencyPolicy(new SimpleTaskConcurrencyPolicy(30))
				.setProcessingPolicy(new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(10)))
				.setRetryPolicy(new ExponentialTaskRetryPolicy()
						.setDelay(Duration.ofSeconds(2))
						.setMaxCount(10));
	}

	public ITaskHandler addDepositEventHandler(AutoTransferProcessor autoTransferProcessor) {
		return new TaskHandlerAdapter(type -> type.startsWith(BALANCE_DEPOSIT_EVENT), autoTransferProcessor)
				.setConcurrencyPolicy(new SimpleTaskConcurrencyPolicy(2))
				.setProcessingPolicy(new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(10)))
				.setRetryPolicy(new ExponentialTaskRetryPolicy()
						.setDelay(Duration.ofSeconds(10))
						.setMaxCount(10));
	}

	public <T> ITaskHandler createDepositTaskHandler(AutoTransferProcessor autoTransferProcessor) {
		return new TaskHandlerAdapter((type) -> type.startsWith(TaskType.DEPOSIT_TRANSACTION.name()), autoTransferProcessor)
				.setConcurrencyPolicy(new SimpleTaskConcurrencyPolicy(2))
				.setProcessingPolicy(new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(30))
						// make sure to include this bucket in the `tw-tasks.additional-processing-buckets` list TODO:
					//	.setProcessingBucket("autotransfer")
		)
				// 5s 20s 1m20s 5m20s 20m
				.setRetryPolicy(new ExponentialTaskRetryPolicy().setDelay(Duration.ofSeconds(5)).setMultiplier(4).setMaxCount(5).setMaxDelay(Duration.ofMinutes(20)));
	} */

	@Bean
	ITaskHandler deposiTaskHander() {
		return new DepositTaskHandler();
	}
}
