package com.transferwise.autotransfer.holdlimit.remediation.core;

/**
 * Type of launchpad task created for hold limit breach remediation.
 */
public enum HoldLimitBreachTaskType {
    EXTERNAL_BANK_ACCOUNT,  // Setup external account for withdrawal
    ASSETS,                 // Invest in assets (SG)
    REFUND_TO_SENDER        // Bounce transfer back to sender (MY)
}