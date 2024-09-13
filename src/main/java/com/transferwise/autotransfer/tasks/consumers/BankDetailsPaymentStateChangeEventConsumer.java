package com.transferwise.autotransfer.tasks.consumers;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent;
import com.transferwise.bankdetails.payment.api.event.Topics;
import com.transferwise.tasks.ITasksService;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Slf4j
public class BankDetailsPaymentStateChangeEventConsumer extends KafkaToTaskConsumer<PaymentStateChangedEvent> {

    private static final String PAYMENT_STATE_REJECTED = "REJECTED";

    @Override
    public String getTopicName() {
        return Topics.PAYMENT_STATE_CHANGED;
    }

    @Override
    public Class<PaymentStateChangedEvent> getMessageType() {
        return PaymentStateChangedEvent.class;
    }

    @Override
    public boolean filterAndTransform(PaymentStateChangedEvent event, ConsumerRecord<String, String> record, ITasksService.AddTaskRequest taskRequest) {
        if (paymentRejectedDueToPhLimit(event)) {
            UUID taskId = UUID.nameUUIDFromBytes(
                ("bank-details-payment-rejected-" + event.getBankTransactionId()).getBytes());
            log.info("Handling Rejection for profile {}, transaction {}, task {}",
                event.getProfileId(), event.getBankTransactionId(), taskId);
            taskRequest.setData(record.value().getBytes(StandardCharsets.UTF_8))
                .setTaskId(taskId)
                .setType(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name())
                .setUniqueKey(event.getBankTransactionId().toString())
                .setSubType(event.getProfileId().toString());
            return true;
        } else {
            return false;
        }
    }

    private boolean paymentRejectedDueToPhLimit(PaymentStateChangedEvent event) {
        return PAYMENT_STATE_REJECTED.equalsIgnoreCase(event.getState());
    }
}
