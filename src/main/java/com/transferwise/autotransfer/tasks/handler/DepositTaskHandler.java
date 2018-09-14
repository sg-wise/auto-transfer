package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.AutoTransferProcessor;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;

import java.time.Duration;

import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import org.springframework.beans.factory.annotation.Autowired;

public class DepositTaskHandler implements ITaskHandler {

	@Autowired
	public AutoTransferProcessor processor;

	@Override
	public ITaskProcessor getProcessor() {
		return processor;
	}

	@Override
	public ITaskRetryPolicy getRetryPolicy() {
		return new ExponentialTaskRetryPolicy()
				.setDelay(Duration.ofSeconds(5))
				.setMaxCount(5)
				.setMaxDelay(Duration.ofMinutes(1));
	}

	@Override
	public ITaskConcurrencyPolicy getConcurrencyPolicy() {
		return new SimpleTaskConcurrencyPolicy(2);
	}

	@Override
	public ITaskProcessingPolicy getProcessingPolicy() {
		return new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(30));
	}

	@Override
	public boolean handles(String type) {
		return true; //type.toLowerCase().contains("deposit");
	}
}
