package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.RecurringExcessMoneyCheckTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import lombok.RequiredArgsConstructor;

import java.time.Duration;

@RequiredArgsConstructor
public class RecurringExcessMoneyCheckTaskHandler  implements ITaskHandler {

	private final RecurringExcessMoneyCheckTaskProcessor processor;
	private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
	private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

	@Override
	public ITaskProcessor getProcessor(IBaseTask task) { return processor; }

	@Override
	public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
		return new ExponentialTaskRetryPolicy()
				.setDelay(Duration.ofMinutes(5))
				.setMaxCount(3);
	}

	@Override
	public ITaskConcurrencyPolicy getConcurrencyPolicy(IBaseTask task) { return concurrencyPolicy; }

	@Override
	public ITaskProcessingPolicy getProcessingPolicy(IBaseTask task) { return processingPolicy; }

	@Override
	public boolean handles(IBaseTask task) { return TaskType.RECURRING_EXCESS_MONEY_CHECK.name().equals(task.getType()); }

}
