package com.transferwise.autotransfer.persistence.model;

/**
 * Type of MCA activity.
 * <p>
 * Any of these activities resets inactivity timers for hold limit breach detection.
 */
public enum McaActivityType {
    DEPOSIT,
    WITHDRAW,
    INVEST,
    DIVEST
}