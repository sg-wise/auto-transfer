package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.consumers.DepositIssueFoundEventConsumer;
import com.transferwise.linking.LinkingServiceMessagingQueue;
import com.transferwise.linking.constant.DepositIssueType;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;
import java.util.UUID;

import static com.transferwise.linking.constant.DepositIssueType.*;
import static com.transferwise.linking.constant.DepositIssueType.BALANCE_FALLBACK;
import static com.transferwise.linking.constant.SenderIdentificationMethod.*;
import static com.transferwise.linking.constant.SenderIdentificationMethod.TAX_ID;

@Configuration
@RequiredArgsConstructor
public class DepositIssueEventHandlingConfiguration {
    private final TaskConfigurationHelper taskConfigurationHelper;

    private static final Set<DepositIssueType> SUPPORTED_DEPOSIT_ISSUES = Set.of(
        DEPOSIT_NO_ORDER,
        B_REF_MISMATCH,
        BALANCE_FALLBACK
    );

    private static final Set<SenderIdentificationMethod> SUPPORTED_IDENTIFICATION_METHODS = Set.of(
        VIRTUAL_ESCROW_ACCOUNT, PREF, BREF, APPROVED_SENDER_ACCOUNT, TAX_ID
    );

	@Bean
	public KafkaMessageToTaskConverter<?> depositIssueToTaskConverter() {
		return new DepositIssueFoundEventConsumer().getMessageToTaskConverter();
	}

    @Bean
    public MessageBucket<String, byte[]> depositIssueWkpToTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "linkingDepositIssueFound",
            LinkingServiceMessagingQueue.DEPOSIT_ISSUE_FOUND,
            DepositIssueFoundEvent.class,
            this::depositIssueUniqueIdProviderWkp,
            this::isPreconditionSatisfied,
            this::depositIssueTaskParamsProvider
        );
    }

    private UUID depositIssueUniqueIdProviderWkp(DepositIssueFoundEvent event) {
        return UUID.nameUUIDFromBytes((event.getIssueType() + "-" + event.getBankTransactionId()).getBytes());
    }

    public boolean isPreconditionSatisfied(DepositIssueFoundEvent event) {
        return event.getSenderProfileId() != null &&
            event.getBankTransactionId() != null &&
            (isRandomDepositFlow(event) || isSupportedDepositIssueFlow(event));
    }

    private boolean isRandomDepositFlow(DepositIssueFoundEvent event) {
        return event.getBankTransactionId() != null &&
            RANDOM_DEPOSIT.equals(event.getIssueType()) &&
            NOT_APPLICABLE.equals(event.getIdentifiedBy());
    }

    private static boolean isSupportedDepositIssueFlow(DepositIssueFoundEvent event) {
        return SUPPORTED_DEPOSIT_ISSUES.contains(event.getIssueType()) &&
            SUPPORTED_IDENTIFICATION_METHODS.contains(event.getIdentifiedBy());
    }

    private WkpTwTaskParams<Object> depositIssueTaskParamsProvider(DepositIssueFoundEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.DEPOSIT_ISSUE.name())
            .uniqueId(depositIssueUniqueIdProviderWkp(event))
            .taskPayload(event)
            .build();
    }
}
