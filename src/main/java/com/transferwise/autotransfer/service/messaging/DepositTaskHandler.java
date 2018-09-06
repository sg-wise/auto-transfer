package com.transferwise.autotransfer.service.messaging;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.TaskHandlerAdapter;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;

import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;

import java.time.Duration;
import java.util.function.BiFunction;
import java.util.function.Predicate;

import org.springframework.beans.factory.annotation.Autowired;

public class DepositTaskHandler {

	@Autowired
	public BalanceDepositProcessor processor;

	public <T> ITaskHandler createDepositTaskHandler() {
		return new TaskHandlerAdapter((type) -> type.startsWith(BalanceServiceChannels.TaskType.DEPOSIT_TRANSACTION.toString()), processor)
				.setConcurrencyPolicy(new SimpleTaskConcurrencyPolicy(2))
				.setProcessingPolicy(new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(30))
						// make sure to include this bucket in the `tw-tasks.additional-processing-buckets` list
						.setProcessingBucket("payout"))
				// 5s 20s 1m20s 5m20s 20m
				.setRetryPolicy(new ExponentialTaskRetryPolicy()
						.setDelay(Duration.ofSeconds(5))
						.setMultiplier(4)
						.setMaxCount(5)
						.setMaxDelay(Duration.ofMinutes(20)));
	}
}
