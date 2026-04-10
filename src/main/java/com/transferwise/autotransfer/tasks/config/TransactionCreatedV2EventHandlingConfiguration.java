package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.handler.AlipayPlusRefundLinkingEventHandler;
import com.transferwise.autotransfer.tasks.processor.AlipayPlusRefundLinkingTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.TransactionCreatedV2EventTaskProcessor;
import com.transferwise.bankstatements.events.TransactionCreatedV2;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import java.math.BigDecimal;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class TransactionCreatedV2EventHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final TransactionCreatedV2EventTaskProcessor balanceDepositProcessor;
    private final AlipayPlusRefundLinkingTaskProcessor alipayPlusRefundProcessor;

    public static final String BANK_TRANSACTION_BALANCE_SOURCE = "Balance";
    public static final String BANK_TRANSACTION_ACTIVE_STATE = "ACTIVE";
    public static final String BANK_TRANSACTION_LINKING_OBJECT_TYPE = "PSP_REF";
    private static final Pattern BANK_TRANSACTION_EXTERNAL_REFERENCE_REGEX = Pattern.compile("^TRANSFER-\\d+$");

    private static final String ALIPAY_PLUS_SOURCE = "ALIPAY_PLUS_JSON";

    @Bean
    public MessageBucket<String, byte[]> transactionCreatedV2EventWkpToTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "transactionReadyToBeLinked",
            KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED,
            TransactionCreatedV2.class,
            this::isInterestedInEvent,
            this::taskParamsProvider
        );
    }

    @Bean
    public ITaskHandler transactionCreatedV2EventTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(
            task -> TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name().equals(task.getType()),
            balanceDepositProcessor
        );
    }

    @Bean
    public ITaskHandler alipayPlusRefundLinkingTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(
            task -> TaskType.ALIPAY_PLUS_REFUND_LINKING.name().equals(task.getType()),
            alipayPlusRefundProcessor
        );
    }

    boolean isInterestedInEvent(TransactionCreatedV2 event) {
        return isBalanceDepositEvent(event) || isAlipayPlusPartialRefundEvent(event);
    }

    private boolean isBalanceDepositEvent(TransactionCreatedV2 event) {
        return BANK_TRANSACTION_ACTIVE_STATE.equalsIgnoreCase(event.getState())
            && BANK_TRANSACTION_BALANCE_SOURCE.equalsIgnoreCase(event.getSource())
            && BANK_TRANSACTION_LINKING_OBJECT_TYPE.equalsIgnoreCase(event.getLinkingObjectType())
            && event.getAmount().compareTo(BigDecimal.ZERO) > 0
            && StringUtils.isNotBlank(event.getLinkingObjectId())
            && StringUtils.isNotBlank(event.getExternalReference())
            && BANK_TRANSACTION_EXTERNAL_REFERENCE_REGEX.matcher(event.getExternalReference()).matches();
    }

    boolean isAlipayPlusPartialRefundEvent(TransactionCreatedV2 event) {
        return BANK_TRANSACTION_ACTIVE_STATE.equalsIgnoreCase(event.getState())
            && ALIPAY_PLUS_SOURCE.equalsIgnoreCase(event.getSource())
            && SiteCurrency.USD.getAlpha3Code().equals(event.getCurrency())
            && event.getAmount().compareTo(BigDecimal.ZERO) > 0
            && StringUtils.isNotBlank(event.getExternalReference())
            && event.getExternalReference().endsWith(AlipayPlusRefundLinkingEventHandler.PARTIAL_REFUND_SUFFIX);
    }

    private WkpTwTaskParams<Object> taskParamsProvider(TransactionCreatedV2 event) {
        if (isAlipayPlusPartialRefundEvent(event)) {
            return WkpTwTaskParams.builder()
                .taskType(TaskType.ALIPAY_PLUS_REFUND_LINKING.name())
                .uniqueId(event.getEventUuid())
                .taskPayload(event)
                .build();
        }
        return WkpTwTaskParams.builder()
            .taskType(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name())
            .uniqueId(event.getEventUuid())
            .taskPayload(event)
            .build();
    }
}
