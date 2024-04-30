package com.transferwise.autotransfer.transferestimates;

public class HistoricalEstimationUtils {

    public enum PayinChannel {
        BALANCE, BANK_TRANSFER
    }

    public enum EstimationTrigger {
        STATE_CHANGE_RECEIVED, API_V3
    }

    public enum MatchedComponentType {
        CONSTANT_DELIVERY_SCHEDULE, UNPLANNED_LIQUIDITY_ISSUES_COMPONENT, LIQUIDITY_ISSUES_COMPONENT, LIQUIDITY_SHORTAGE_COMPONENT_TYPE
    }
}
