package com.transferwise.autotransfer.tasks;

import com.google.common.collect.ImmutableSet;
import com.transferwise.linking.LinkingServiceMessagingQueue;
import com.transferwise.linking.constant.DepositIssueType;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.tasks.ITasksService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

import static com.transferwise.linking.constant.DepositIssueType.*;
import static com.transferwise.linking.constant.SenderIdentificationMethod.MANUAL;

@Slf4j
@Component
@RequiredArgsConstructor
public class DepositIssueFoundEventConsumer extends KafkaToTaskConsumer<DepositIssueFoundEvent> {

    private static final ImmutableSet<DepositIssueType> SUPPORTED_EVENTS = ImmutableSet.of(
            DEPOSIT_NO_ORDER,
            B_REF_MISMATCH,
            BALANCE_FALLBACK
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
                event.getIdentifiedBy() != MANUAL &&
                SUPPORTED_EVENTS.contains(event.getIssueType());
    }
}
