package com.transferwise.autotransfer.persistence.model.holdlimitexceeded;

public enum HoldLimitBreachClosingReason {
    EXCESS_MONEY_ACCOUNT,
    ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT,
    REFUND_TO_SENDER,
    RESERVATION_RELEASED,
    MANUALLY_CLOSED,
}
