package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.RecurringExcessMoneyCheckTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.ChainedTaskRetryPolicy;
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
import java.util.Arrays;

@RequiredArgsConstructor
public class RecurringExcessMoneyCheckTaskHandler  implements ITaskHandler {

	public static final Long SCHEDULED_RETRY_DELAY_HOURS = 1L;

	private final RecurringExcessMoneyCheckTaskProcessor processor;
	private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
	private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

	@Override
	public ITaskProcessor getProcessor(IBaseTask task) { return processor; }

	@Override
	public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
		ITaskRetryPolicy linearRetryPolicyOnSuccess = new ExponentialTaskRetryPolicy()
				.setDelay(Duration.ofHours(SCHEDULED_RETRY_DELAY_HOURS))
				.setMaxDelay(Duration.ofHours(SCHEDULED_RETRY_DELAY_HOURS)) // Use max delay to guard retry duration, shouldn't be needed
				.setMultiplier(1)
				.setTriesDelta(1) // temporary fix https://rollbar.com/Wise/auto-transfer/items/421
				.setMaxCount(2); // same as above
		ITaskRetryPolicy exponentialRetryPolicyOnFailure = new ExponentialTaskRetryPolicy()
				.setDelay(Duration.ofMinutes(5))
				.setMaxCount(3);
		return new ChainedTaskRetryPolicy(){
			@Override
			public boolean resetTriesCountOnSuccess(IBaseTask task) {
				return true;
			}
		}.setRetryPolicies(Arrays.asList(linearRetryPolicyOnSuccess, exponentialRetryPolicyOnFailure));
	}

	@Override
	public ITaskConcurrencyPolicy getConcurrencyPolicy(IBaseTask task) { return concurrencyPolicy; }

	@Override
	public ITaskProcessingPolicy getProcessingPolicy(IBaseTask task) { return processingPolicy; }

	@Override
	public boolean handles(IBaseTask task) { return TaskType.RECURRING_EXCESS_MONEY_CHECK.name().equals(task.getType()); }

}
