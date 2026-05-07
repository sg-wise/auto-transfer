package com.transferwise.autotransfer.persistence.model;

/**
 * Reason why a HoldLimitBreach was closed.
 */
public enum BreachClosingReason {
    REMEDIATED_AUTO,      // Auto-transferred successfully
    REMEDIATED_MANUAL,    // Customer completed task
    CANCELLED,            // Cancelled by ops/system
    EXPIRED               // Breach no longer relevant
}