package com.transferwise.autotransfer.tasks;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.ExceptionUtils;
import com.transferwise.common.baseutils.jackson.JsonConverter;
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
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import com.wise.kafka.processor.api.duplicates.UniqueKey;
import com.wise.kafka.processor.api.message.Message;
import com.wise.kafka.processor.api.message.ProcessableMessage;
import com.wise.kafka.processor.api.message.handling.BatchProcessor;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

@Slf4j
@Service
public class TaskConfigurationHelper {

	private final JsonConverter jsonConverter;
    private final ITasksService tasksService;
    private final ObjectMapper objectMapper;

	public TaskConfigurationHelper(
			ITasksService tasksService,
			ObjectMapper objectMapper) {
		this.jsonConverter = DefaultJsonConverter.instance();
        this.tasksService = tasksService;
        this.objectMapper = objectMapper;
	}

	public final ITaskConcurrencyPolicy defaultTaskConcurrencyPolicy = new SimpleTaskConcurrencyPolicy(4);
	public final ITaskProcessingPolicy defaultTaskProcessingPolicy =
			new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(5));
	public final ITaskRetryPolicy defaultTaskRetryPolicy =
			new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(5)).setMaxCount(3).setMaxDelay(Duration.ofMinutes(10));

    // For processing resiliently without order
    public <M> MessageBucket<String, byte[]> buildWkpToTwTaskHandler(
        WkpDsl wkpDsl,
        String bucketId,
        String kafkaTopicName,
        Class<M> eventClazz,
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
                ).errorHandler(ehb -> ehb
                    .exponentialBackoff(4, Duration.ofMillis(500), 5, Duration.ofSeconds(40))
                ).concurrency(cb -> cb.simple(1))
                // Optimisation no duplicates handling is needed as that is done by tw-tasks.
                // No DLT is needed as tw-tasks creation will not fail, and we already use key-as-lane.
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
