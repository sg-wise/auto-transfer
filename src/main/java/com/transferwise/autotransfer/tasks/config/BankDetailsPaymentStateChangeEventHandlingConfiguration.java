package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.consumers.BankDetailsPaymentStateChangeEventConsumer;
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent;
import com.transferwise.bankdetails.payment.api.event.Topics;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class BankDetailsPaymentStateChangeEventHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private static final String PAYMENT_STATE_REJECTED = "REJECTED";

	@Bean
	public KafkaMessageToTaskConverter<?> bankTransactionIssueEventToTask() {
		return new BankDetailsPaymentStateChangeEventConsumer().getMessageToTaskConverter();
	}

    @Bean
    public MessageBucket<String, byte[]> bankTransactionIssueEventWkpToTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "bankDetailsPaymentStateChange",
            Topics.PAYMENT_STATE_CHANGED,
            PaymentStateChangedEvent.class,
            this::paymentStateChangedIdProviderWkp,
            this::shouldProcessPaymentStateChangeEvent,
            this::paymentStateChangedWkpTwTaskParamsProvider
        );
    }

    private UUID paymentStateChangedIdProviderWkp(PaymentStateChangedEvent event) {
        return UUID.nameUUIDFromBytes(event.getBankTransactionId().toString().getBytes());
    }

    private boolean shouldProcessPaymentStateChangeEvent(PaymentStateChangedEvent event) {
        return PAYMENT_STATE_REJECTED.equalsIgnoreCase(event.getState());
    }

    private WkpTwTaskParams<Object> paymentStateChangedWkpTwTaskParamsProvider(PaymentStateChangedEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name())
            .uniqueId(paymentStateChangedIdProviderWkp(event))
            .taskPayload(event)
            .build();
    }
}
