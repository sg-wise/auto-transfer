package com.transferwise.autotransfer.persistence.model;

/**
 * Type of trigger that caused a hold limit breach to be detected.
 */
public enum BreachTriggerType {
    EVENT_BASED,      // Triggered by balance/profile/investment event
    SCHEDULE_BASED    // Triggered by cron job (90-day check, EOD check)
}