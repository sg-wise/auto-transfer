package com.transferwise.autotransfer.tasks;

import lombok.experimental.UtilityClass;

@UtilityClass
public class KafkaTopics {
    public static final String BALANCE_DEPOSIT_EVENT_TOPIC = "balance.transactionStep.v2.deposit";
}
