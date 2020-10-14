package com.transferwise.autotransfer.tasks;

public enum TaskType {
    NONE,
    EXCESS_MONEY_CHECK,
    EXCESS_MONEY_TRANSFER,
    MISSING_EXTERNAL_ACCOUNT_NOTIFICATION,
    RECEIVE_ONLY_DEPOSIT_TRANSACTION,
    DEPOSIT_ISSUE;
}
