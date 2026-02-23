package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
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
import com.wise.kafka.processor.api.message.handling.ErrorHandler;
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

	public TaskConfigurationHelper(ITasksService tasksService) {
		this.jsonConverter = DefaultJsonConverter.instance();
        this.tasksService = tasksService;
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
                    if (isPoisonPill(message)) {
                        return new BatchProcessor.ProcessResult().setResultCode(BatchProcessor.ProcessResult.ResultCode.DONE);
                    }

                    var event = deserialize(message, eventClazz, kafkaTopicName);
                    var wkpTaskParams = taskParams.apply(event);
                    if (wkpTaskParams != null) {
                        tasksService.addTask(wkpTaskParams.buildTwTaskAddRequest());
                    }
                    return new BatchProcessor.ProcessResult().setResultCode(BatchProcessor.ProcessResult.ResultCode.DONE);
                }).messageFilter(message -> { // Having a message filter we filter before processor gets executed
                    if (isPoisonPill(message)) {
                        return false;
                    }

                    var event = deserialize(message, eventClazz, kafkaTopicName);
                    return addTaskPredicate.test(event);
                }).processingPolicy(ppb -> ppb.keyAsLane().keyAsEntity()
                ).duplicatesHandlingEnabled(false
                ).errorHandler(ehb -> ehb.exponentialBackoff(4, Duration.ofMillis(500), 5, Duration.ofSeconds(40))
                ).concurrency(cb -> cb.simple(1))
                // Optimisation no duplicates handling is needed as that is done by tw-tasks.
                // No DLT is needed as tw-tasks creation will not fail, and we already use key-as-lane.
            ).withoutDeadLetters()
        );
    }

    // For sync processing using twTask as failure fallback
    public <M> MessageBucket<String, byte[]> buildWkpToSyncProcessor(
        WkpDsl wkpDsl,
        String bucketId,
        String kafkaTopicName,
        Class<M> eventClazz,
        Predicate<M> shouldProcessPredicate,
        Function<M, Void> processor,
        Function<M, WkpTwTaskParams<Object>> taskParams,
        Function<M, UUID> uniqueIdProvider) {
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
                .processor(message -> processEvent(message, eventClazz, kafkaTopicName, processor))
                .messageFilter(message -> {
                    // Having a message filter we filter before processor gets executed
                    var event = deserialize(message, eventClazz, kafkaTopicName);
                    return shouldProcessPredicate.test(event);
                }).processingPolicy(ppb -> ppb.keyAsLane().keyAsEntity()
                    .uniqueKey(message -> UniqueKey.of(bucketId, getUniqueId(uniqueIdProvider, message, eventClazz, kafkaTopicName)))
                ).errorHandler(ehb -> ehb
                    .special((eh, t) -> {
                        if (eh.getRetriesCount() < 3) {
                            return ErrorHandler.HandleErrorResult.retry("error");
                        }
                        var message = eh.getFirstMessage();
                        var event = deserialize(message, eventClazz, kafkaTopicName);
                        var wkpTaskParams = taskParams.apply(event);
                        if (wkpTaskParams != null) {
                            tasksService.addTask(wkpTaskParams.buildTwTaskAddRequest());
                        }
                        return ErrorHandler.HandleErrorResult.done();
                    })
                ).retryPolicy((rp, t) -> Duration.ofSeconds(5 + 30L * rp.getRetriesCount())
                ).duplicatesHandling(dhb -> dhb.transactional(true)
                ).concurrency(cb -> cb.simple(1))
            ).withoutDeadLetters()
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
            return message.getValueAsObject(clazz);
        } catch (Exception ex) {
            log.error("Error in deserializing message for class: {} and topic: {}", clazz, topic, ex);
            return null; // Avoid creating a poison pill to block all messages in partition and re-process the events if required
        }
    }

    private <M> BatchProcessor.ProcessResult processEvent(ProcessableMessage<String, byte[]> message, Class<M> eventClazz, String kafkaTopicName, Function<M, Void> processor) {
        var event = deserialize(message, eventClazz, kafkaTopicName);
        try {
            processor.apply(event);
        } catch (Exception ex) {
            log.info("Error in processing event for topic: {} and error: {}", kafkaTopicName, ex.getMessage(), ex);
            throw ex; // re-throw error to trigger retry
        }
        return BatchProcessor.ProcessResult.done();
    }

    private <M> UUID getUniqueId(Function<M, UUID> uniqueIdProvider, Message<String, byte[]> message,
                                 Class<M> eventClazz, String kafkaTopicName) {
        if (isPoisonPill(message)) {
            return UUID.randomUUID();
        }

        return Optional.ofNullable(deserialize(message, eventClazz, kafkaTopicName))
            .map(uniqueIdProvider)
            .orElse(UUID.randomUUID());
    }

    private boolean isPoisonPill(Message<?, ?> message) {
        return KafkaTopics.TRANSFER_STATE_CHANGE.equals(message.getTopic())
            && message.getPartition() == 2
            && message.getOffset() == 1667105633;
    }

}
