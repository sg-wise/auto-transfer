package com.transferwise.autotransfer.tasks;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.TaskHandlerAdapter;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.transferwise.tasks.helpers.kafka.messagetotask.CorruptedMessageRecoveryStrategy;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageHandlerFactory;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

@Slf4j
@Service
public class TaskConfigurationHelper {

	private final MeterRegistry meterRegistry;
	private final JsonConverter jsonConverter;
	private final KafkaMessageHandlerFactory kafkaMessageHandlerFactory;

	public TaskConfigurationHelper(
			ITasksService tasksService,
			ObjectMapper objectMapper,
			MeterRegistry meterRegistry,
			JsonConverter jsonConverter) {
		this.meterRegistry = meterRegistry;
		this.jsonConverter = jsonConverter;
		this.kafkaMessageHandlerFactory = new KafkaMessageHandlerFactory(tasksService, objectMapper);
	}

	public final ITaskConcurrencyPolicy defaultTaskConcurrencyPolicy = new SimpleTaskConcurrencyPolicy(4);
	public final ITaskProcessingPolicy defaultTaskProcessingPolicy =
			new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(5));
	public final ITaskRetryPolicy defaultTaskRetryPolicy =
			new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(5)).setMaxCount(3).setMaxDelay(Duration.ofMinutes(10));

	public <M> IKafkaMessageHandler<String> buildKafkaToTwTaskHandler(
			String kafkaTopicName,
			Class<M> eventClazz,
			Predicate<M> addTaskPredicate,
			String taskType,
			@Nullable CorruptedMessageRecoveryStrategy corruptedMessageRecoveryStrategy,
			@Nullable Function<M, UUID> taskIdProvider) {

		return kafkaMessageHandlerFactory.createResilientHandler(

				Optional.ofNullable(corruptedMessageRecoveryStrategy)
				        .orElse(
						        (messageType, record, exception) -> {
							        log.error("Error occurred - ignoring message of type {} from topic {}",
							                  messageType.getSimpleName(), record, exception);
							        logMetric("kafka.incoming.error", record, taskType);
						        }),

				eventClazz,

				(event, record, addTaskRequest) -> {
					logMetric("kafka.incoming.total", record, taskType);

					if (addTaskPredicate.test(event)) {
						addTaskRequest
								.setTaskId(Optional.ofNullable(taskIdProvider).map(fn -> fn.apply(event)).orElse(null))
								.setData(jsonConverter.fromObjectToBytes(event))
								.setType(taskType);
						logMetric("kafka.incoming.processing", record, taskType);
						return true;
					}

					logMetric("kafka.incoming.skipped", record, taskType);
					return false;
				},
				new IKafkaMessageHandler.Topic().setAddress(kafkaTopicName));
	}

    public <M> IKafkaMessageHandler<String> buildKafkaToMultipleTwTaskHandler(
        String kafkaTopicName,
        Class<M> eventClazz,
        Function<M, Set<TaskType>> taskTypeProvider,
        @Nullable BiFunction<M, String, UUID> taskIdProvider) {
        return buildKafkaToMultipleTwTaskHandler(kafkaTopicName, eventClazz, taskTypeProvider, null, taskIdProvider);
    }

    public <M> IKafkaMessageHandler<String> buildKafkaToMultipleTwTaskHandler(
        String kafkaTopicName,
        Class<M> eventClazz,
        Function<M, Set<TaskType>> taskTypeProvider,
        @Nullable CorruptedMessageRecoveryStrategy corruptedMessageRecoveryStrategy,
        @Nullable BiFunction<M, String, UUID> taskIdProvider) {

        return kafkaMessageHandlerFactory.createResilientHandler(

            Optional.ofNullable(corruptedMessageRecoveryStrategy)
                .orElse(
                    (messageType, record, exception) -> {
                        log.error("Error occurred - ignoring message of type {} from topic {}",
                            messageType.getSimpleName(), record, exception);
                        logMetric("kafka.incoming.error", record, null);
                    }),

            eventClazz,

            (event, record, addTaskRequest) -> {
                logMetric("kafka.incoming.total", record, null);

                Set<TaskType> taskTypes = Optional.ofNullable(taskTypeProvider).map(fn -> fn.apply(event)).orElse(Set.of());

                if (!CollectionUtils.isEmpty(taskTypes)) {
                    taskTypes.forEach(taskType -> {
                        addTaskRequest
                            .setTaskId(Optional.ofNullable(taskIdProvider).map(fn -> fn.apply(event, taskType.name())).orElse(null))
                            .setData(jsonConverter.fromObjectToBytes(event))
                            .setType(taskType.name());
                        logMetric("kafka.incoming.processing", record, taskType.name());
                    });
                    return true;
                }

                logMetric("kafka.incoming.skipped", record, null);
                return false;
            },
            new IKafkaMessageHandler.Topic().setAddress(kafkaTopicName));
    }

	public <M> IKafkaMessageHandler<String> buildKafkaToTwTaskHandler(
			String kafkaTopicName,
			Class<M> eventClazz,
			Predicate<M> addTaskPredicate,
			String taskType,
			@Nullable Function<M, UUID> taskIdProvider) {

		return buildKafkaToTwTaskHandler(
				kafkaTopicName, eventClazz, addTaskPredicate, taskType, null, taskIdProvider);
	}

	public ITaskHandler buildTaskHandler(@NonNull String taskType, @NonNull ITaskProcessor processor) {
		return buildTaskHandler(
				task -> taskType.equals(task.getType()),
				processor
       );
	}

	public ITaskHandler buildTaskHandler(Predicate<IBaseTask> handlesPredicate, ITaskProcessor processor) {
		return buildTaskHandler(handlesPredicate, processor, defaultTaskRetryPolicy);
	}

	public ITaskHandler buildTaskHandler(Predicate<IBaseTask> handlesPredicate, ITaskProcessor processor, ITaskRetryPolicy taskRetryPolicy) {
		TaskHandlerAdapter handlerAdapter = new TaskHandlerAdapter();
		handlerAdapter.setConcurrencyPolicy(defaultTaskConcurrencyPolicy);
		handlerAdapter.setProcessingPolicy(defaultTaskProcessingPolicy);
		handlerAdapter.setRetryPolicy(taskRetryPolicy);
		handlerAdapter.setHandlesPredicate(handlesPredicate);
		handlerAdapter.setProcessor(processor);
		return handlerAdapter;
	}

	public <T> ISyncTaskProcessor buildSyncTaskProcessor(Class<T> payloadClazz, BiFunction<ITask, T, ISyncTaskProcessor.ProcessResult.ResultCode> processor) {
		return (task) -> {
			T payload = jsonConverter.toObject(task.getData(), payloadClazz);
			ISyncTaskProcessor.ProcessResult.ResultCode result = processor.apply(task, payload);
			return new ISyncTaskProcessor.ProcessResult().setResultCode(result);
		};
	}

	private void logMetric(String counterName, ConsumerRecord<String, String> record, String taskType) {
		if (record != null) {
            meterRegistry.counter(counterName, "topic", record.topic(), "task_type", taskType != null ? taskType : "NA").increment();
		}
	}
}
