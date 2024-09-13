package com.transferwise.autotransfer.tasks.consumers;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.linking.LinkingServiceMessagingQueue;
import com.transferwise.linking.constant.DepositIssueType;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.tasks.ITasksService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import static com.transferwise.linking.constant.DepositIssueType.*;
import static com.transferwise.linking.constant.SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT;
import static com.transferwise.linking.constant.SenderIdentificationMethod.BREF;
import static com.transferwise.linking.constant.SenderIdentificationMethod.NOT_APPLICABLE;
import static com.transferwise.linking.constant.SenderIdentificationMethod.PREF;
import static com.transferwise.linking.constant.SenderIdentificationMethod.TAX_ID;
import static com.transferwise.linking.constant.SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT;

@Slf4j
@Component
@RequiredArgsConstructor
public class DepositIssueFoundEventConsumer extends KafkaToTaskConsumer<DepositIssueFoundEvent> {

    private static final Set<DepositIssueType> SUPPORTED_DEPOSIT_ISSUES = Set.of(
            DEPOSIT_NO_ORDER,
            B_REF_MISMATCH,
            BALANCE_FALLBACK
    );

    private static final Set<SenderIdentificationMethod> SUPPORTED_IDENTIFICATION_METHODS = Set.of(
        VIRTUAL_ESCROW_ACCOUNT, PREF, BREF, APPROVED_SENDER_ACCOUNT, TAX_ID
    );


    @Override
    public String getTopicName() {
        return LinkingServiceMessagingQueue.DEPOSIT_ISSUE_FOUND;
    }

    @Override
    public Class<DepositIssueFoundEvent> getMessageType() {
        return DepositIssueFoundEvent.class;
    }

    @Override
    public boolean filterAndTransform(DepositIssueFoundEvent event, ConsumerRecord<String, String> record, ITasksService.AddTaskRequest taskRequest) {
        if (isPreconditionSatisfied(event)) {
            taskRequest.setData(record.value().getBytes(StandardCharsets.UTF_8))
                    .setTaskId(event.eventId)
                    .setType(TaskType.DEPOSIT_ISSUE.name())
                    .setUniqueKey(event.getIssueType() + "-" + event.getBankTransactionId())
                    .setSubType(event.getBankTransactionId().toString());
            return true;
        } else {
            log.info("Precondition failed: " + event.toString() );
            return false;
        }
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
}
