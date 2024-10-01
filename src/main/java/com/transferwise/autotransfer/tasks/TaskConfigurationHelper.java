package com.transferwise.autotransfer.tasks;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.transferwise.autotransfer.tasks.config.TaskParams;
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.baseutils.ExceptionUtils;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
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
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import com.wise.kafka.processor.api.duplicates.UniqueKey;
import com.wise.kafka.processor.api.message.Message;
import com.wise.kafka.processor.api.message.ProcessableMessage;
import com.wise.kafka.processor.api.message.handling.BatchProcessor;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import jakarta.annotation.Nullable;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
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
    private final ITasksService tasksService;
    private final ObjectMapper objectMapper;
    private final ISystemOptionService systemOptionService;

	public TaskConfigurationHelper(
			ITasksService tasksService,
			ObjectMapper objectMapper,
			MeterRegistry meterRegistry,
            ISystemOptionService systemOptionService) {
		this.meterRegistry = meterRegistry;
		this.jsonConverter = DefaultJsonConverter.instance();
		this.kafkaMessageHandlerFactory = new KafkaMessageHandlerFactory(tasksService, objectMapper);
        this.tasksService = tasksService;
        this.objectMapper = objectMapper;
        this.systemOptionService = systemOptionService;
	}

	public final ITaskConcurrencyPolicy defaultTaskConcurrencyPolicy = new SimpleTaskConcurrencyPolicy(4);
	public final ITaskProcessingPolicy defaultTaskProcessingPolicy =
			new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(5));
	public final ITaskRetryPolicy defaultTaskRetryPolicy =
			new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(5)).setMaxCount(3).setMaxDelay(Duration.ofMinutes(10));

    @Deprecated(forRemoval = true)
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
        Function<M, Set<TaskParams>> taskTypeProvider,
        @Nullable BiFunction<M, String, UUID> taskIdProvider) {
        return buildKafkaToMultipleTwTaskHandler(kafkaTopicName, eventClazz, taskTypeProvider, null, taskIdProvider);
    }

    public <M> IKafkaMessageHandler<String> buildKafkaToMultipleTwTaskHandler(
        String kafkaTopicName,
        Class<M> eventClazz,
        Function<M, Set<TaskParams>> taskTypeProvider,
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

                Set<TaskParams> taskParamsSet = Optional.ofNullable(taskTypeProvider).map(fn -> fn.apply(event)).orElse(Set.of());

                if (!CollectionUtils.isEmpty(taskParamsSet)) {
                    taskParamsSet.forEach(taskParams -> {
                        ZonedDateTime taskScheduleTime = ZonedDateTime.now(ClockHolder.getClock());
                        if(taskParams.getDelayInMillis() != null) {
                            taskScheduleTime = taskScheduleTime.plus(taskParams.getDelayInMillis().toMillis(), ChronoUnit.MILLIS);
                        }

                        addTaskRequest
                            .setTaskId(Optional.ofNullable(taskIdProvider).map(fn -> fn.apply(event, taskParams.getTaskType().name())).orElse(null))
                            .setData(jsonConverter.fromObjectToBytes(event))
                            .setRunAfterTime(taskScheduleTime)
                            .setType(taskParams.getTaskType().name());
                        logMetric("kafka.incoming.processing", record, taskParams.getTaskType().name());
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

    // For processing resiliently without order
    public <M> MessageBucket<String, byte[]> buildWkpToTwTaskHandler(
        WkpDsl wkpDsl,
        String bucketId,
        String kafkaTopicName,
        Class<M> eventClazz,
        Function<M, UUID> uniqueIdProvider,
        Predicate<M> addTaskPredicate,
        Function<M, WkpTwTaskParams<Object>> taskParams) {
        return wkpDsl.messageBucket(mbb -> mbb
            .of(bucketId)
            .forMessagesWithOrderedTimestamps()
            .source(msb -> msb.of("main", kafkaTopicName)
                .partitionLockingEnabled(false)
                .mainStream(ms ->
                    ms.of("main")
                        .maximumInProgressWaitTimeOnPartitionRevoke(Duration.ZERO)
                )
            ).handler(mhb -> mhb
                .processor(message -> {
                    var event = deserialize(message, eventClazz, kafkaTopicName);
                    var wkpTaskParams = taskParams.apply(event);
                    if (wkpTaskParams != null) {
                        tasksService.addTask(wkpTaskParams.buildTwTaskAddRequest());
                    }
                    return new BatchProcessor.ProcessResult().setResultCode(BatchProcessor.ProcessResult.ResultCode.DONE);
                }).messageFilter(message -> { // Having a message filter we filter before processor gets executed
                    var event = deserialize(message, eventClazz, kafkaTopicName);
                    return addTaskPredicate.test(event);
                }).processingPolicy(ppb -> ppb.keyAsLane().keyAsEntity()
                    .uniqueKey(message -> UniqueKey.of(bucketId, getUniqueId(uniqueIdProvider, message, eventClazz, kafkaTopicName)))
                ).errorHandler(ehb -> ehb
                    .exponentialBackoff(4, Duration.ofMillis(500), 5, Duration.ofSeconds(40))
                ).duplicatesHandling(dhb -> dhb.transactional(true)
                ).concurrency(cb -> cb.simple(1))
            )
        );
    }

    // For processing using DLT with order
    public <M> MessageBucket<String, byte[]> buildWkpToProcessorWithDlt(
        WkpDsl wkpDsl,
        String bucketId,
        String kafkaTopicName,
        Class<M> eventClazz,
        Predicate<M> shouldProcessPredicate,
        Function<ProcessableMessage<String, byte[]>, BatchProcessor.ProcessResult> processor,
        Function<M, UUID> uniqueIdProvider,
        String deadLetterTopic) {
        return wkpDsl.messageBucket(mbb -> mbb
            .of(bucketId)
            .forMessagesWithOrderedTimestamps()
            .source(msb -> msb.of("main", kafkaTopicName)
                .partitionLockingEnabled(false)
                .mainStream(ms ->
                    ms.of("main")
                        .maximumInProgressWaitTimeOnPartitionRevoke(Duration.ZERO)
                        .sendProblematicMessagesToDlt(true)
                )
            ).handler(mhb -> mhb
                .processor(processor::apply)
                .messageFilter(message -> {
                    // Having a message filter we filter before processor gets executed
                    var event = deserialize(message, eventClazz, kafkaTopicName);
                    return shouldProcessPredicate.test(event);
                }).processingPolicy(ppb -> ppb.keyAsLane().keyAsEntity()
                    .uniqueKey(message -> UniqueKey.of(bucketId, getUniqueId(uniqueIdProvider, message, eventClazz, kafkaTopicName)))
                ).errorHandler(ehb -> ehb
                    // Retry for about a minute and then send to DLT
                    .exponentialBackoff(4, Duration.ofMillis(500), 5, Duration.ofSeconds(40))
                ).duplicatesHandling(dhb -> dhb.transactional(true)
                ).concurrency(cb -> cb.simple(1))
            )
            .deadLetters(dlsb -> dlsb
                .standard()
                .forwarder(dlfb -> dlfb.to(deadLetterTopic))
            )
        );
    }

	public ITaskHandler buildTaskHandler(@NonNull String taskType, @NonNull ITaskProcessor processor) {
		return buildTaskHandler(
				task -> taskType.equals(task.getType()),
				processor
       );
	}

    public ITaskHandler buildTaskHandler(@NonNull String taskType, @NonNull ITaskProcessor processor, ITaskRetryPolicy taskRetryPolicy) {
        return buildTaskHandler(
            task -> taskType.equals(task.getType()),
            processor,
            taskRetryPolicy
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

    public boolean shouldSkipTaskProcessingForWkpMigration(ITask task) {
        if (task.getSubType() != null && task.getSubType().startsWith(WkpTwTaskParams.WKP_SUB_TYPE)) {
            return !systemOptionService.getBooleanValue(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED, false);
        } else {
            // Stop processing using old consumer if flag is enabled
            return systemOptionService.getBooleanValue(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED, false);
        }
    }

    private <T> T deserialize(Message<String, byte[]> message, Class<T> clazz, String topic) {
        try {
            return ExceptionUtils.doUnchecked(() -> objectMapper.readValue(message.getValue(), clazz));
        } catch (Exception ex) {
            log.error("Error in deserializing message for class: {} and topic: {}", clazz, topic, ex);
            return null; // Avoid creating a poison pill to block all messages in partition and re-process the events if required
        }
    }

    private <M> UUID getUniqueId(Function<M, UUID> uniqueIdProvider, Message<String, byte[]> message,
                                 Class<M> eventClazz, String kafkaTopicName) {
        return Optional.ofNullable(deserialize(message, eventClazz, kafkaTopicName))
            .map(uniqueIdProvider)
            .orElse(UUID.randomUUID());
    }
}
