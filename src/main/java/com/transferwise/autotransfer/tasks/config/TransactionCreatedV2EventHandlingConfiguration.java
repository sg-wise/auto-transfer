package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.TransactionCreatedV2EventTaskProcessor;
import com.transferwise.bankstatements.events.TransactionCreatedV2;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.regex.Pattern;

@Configuration
@RequiredArgsConstructor
public class TransactionCreatedV2EventHandlingConfiguration {

	private final TaskConfigurationHelper taskConfigurationHelper;
	private final TransactionCreatedV2EventTaskProcessor processor;

	public static final String BANK_TRANSACTION_BALANCE_SOURCE = "Balance";
	public static final String BANK_TRANSACTION_ACTIVE_STATE = "ACTIVE";
	public static final String BANK_TRANSACTION_LINKING_OBJECT_TYPE = "PSP_REF";
	private static final Pattern BANK_TRANSACTION_EXTERNAL_REFERENCE_REGEX = Pattern.compile("^TRANSFER-\\d+$");

	@Bean
	public IKafkaMessageHandler<String> transactionCreatedV2EventToTask() {
		return taskConfigurationHelper.buildKafkaToTwTaskHandler(
				KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED,
				TransactionCreatedV2.class,
				this::isInterestedInEvent,
				TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(),
				null
		);
	}

    @Bean
    public MessageBucket<String, byte[]> transactionCreatedV2EventWkpToTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "transactionReadyToBeLinked",
            KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED,
            TransactionCreatedV2.class,
            this::transactionReadyToBeLinkedUniqueIdProvider,
            this::isInterestedInEvent,
            this::transactionReadyToBeLinkedTaskParamsProvider
        );
    }

    @Bean
    public ITaskHandler transactionCreatedV2EventTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(
            task -> TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name().equals(task.getType()),
            processor
        );
    }

    private boolean isInterestedInEvent(TransactionCreatedV2 event) {
        return BANK_TRANSACTION_ACTIVE_STATE.equalsIgnoreCase(event.getState())
            && BANK_TRANSACTION_BALANCE_SOURCE.equalsIgnoreCase(event.getSource())
            && BANK_TRANSACTION_LINKING_OBJECT_TYPE.equalsIgnoreCase(event.getLinkingObjectType())
            && event.getAmount().compareTo(BigDecimal.ZERO) > 0
            && StringUtils.isNotBlank(event.getLinkingObjectId())
            && StringUtils.isNotBlank(event.getExternalReference())
            && BANK_TRANSACTION_EXTERNAL_REFERENCE_REGEX.matcher(event.getExternalReference()).matches();
    }

    private UUID transactionReadyToBeLinkedUniqueIdProvider(TransactionCreatedV2 event) {
        return event.getEventUuid();
    }

    private WkpTwTaskParams<Object> transactionReadyToBeLinkedTaskParamsProvider(TransactionCreatedV2 event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name())
            .uniqueId(transactionReadyToBeLinkedUniqueIdProvider(event))
            .taskPayload(event)
            .build();
    }
}
