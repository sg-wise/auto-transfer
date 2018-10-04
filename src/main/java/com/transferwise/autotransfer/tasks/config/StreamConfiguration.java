package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.autotransfer.tasks.DepositEventConsumer;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.TaskHandlerAdapter;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class StreamConfiguration {

	@Autowired
	@Qualifier("balance_deposit_pipeline")
	private AutoTransferPipeline pipelineProcessor;

	@Autowired
	private JsonConverter jsonConverter;

	@Bean
	public KafkaMessageToTaskConverter depositMesageToTaskConverter() {
			return new DepositEventConsumer().getMessageToTaskConverter();
	}

	//@Bean
	public ITaskHandler executePayoutTaskHandler() {
		return new TaskHandlerAdapter((type) -> type.startsWith(TaskType.DEPOSIT_TRANSACTION.name()), (ISyncTaskProcessor) task -> {
			DepositEvent command = jsonConverter.toObject(task.getData(), DepositEvent.class);
			pipelineProcessor.process(command);
			return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
		})
				.setConcurrencyPolicy(new SimpleTaskConcurrencyPolicy(1))
				.setProcessingPolicy(new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(2))
						// make sure to include this bucket in the `tw-tasks.additional-processing-buckets` list
						.setProcessingBucket("auto-transfer"))
				// 5s 20s 1m20s 5m20s 20m
				.setRetryPolicy(new ExponentialTaskRetryPolicy()
						.setDelay(Duration.ofSeconds(5))
						.setMultiplier(4)
						.setMaxCount(5)
						.setMaxDelay(Duration.ofMinutes(10)));
	}
}
