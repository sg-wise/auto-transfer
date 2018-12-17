package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.DepositTaskProcessor;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;

@RequiredArgsConstructor
@AllArgsConstructor
@Slf4j
public class DepositTaskHandler implements ITaskHandler {

	@Autowired
	public DepositTaskProcessor processor;
	private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(2);
	private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

	@Override
	public ITaskProcessor getProcessor() {
		return processor;
	}

	@Override
	public ITaskRetryPolicy getRetryPolicy() {
		return new ExponentialTaskRetryPolicy()
				.setDelay(Duration.ofSeconds(60))
				.setMultiplier(2)
				.setMaxCount(1)
				.setMaxDelay(Duration.ofMinutes(20));
	}

	@Override
	public ITaskConcurrencyPolicy getConcurrencyPolicy() {
		return concurrencyPolicy;
	}

	@Override
	public ITaskProcessingPolicy getProcessingPolicy() {
		return processingPolicy;
	}

	@Override
	public boolean handles(String type) {
		return TaskType.DEPOSIT_TRANSACTION.name().equals(type);
	}
}
