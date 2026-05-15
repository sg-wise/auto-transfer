package com.transferwise.autotransfer.persistence.model;

/**
 * Type of hold limit control being tracked.
 * <p>
 * Identifies the specific control rule being monitored. Allows multiple
 * control types per country (e.g., India has both 180-day inactivity for
 * personal and auto-sweep for business).
 */
public enum ControlName {
    /**
     * Hong Kong: Business customers cannot hold money if no activity in last 90 days.
     */
    HK_BUSINESS_90_DAY_INACTIVITY
}