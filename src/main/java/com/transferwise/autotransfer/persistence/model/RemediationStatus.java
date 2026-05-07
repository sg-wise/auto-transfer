package com.transferwise.autotransfer.persistence.model;

/**
 * Status of a breach remediation lifecycle.
 */
public enum RemediationStatus {
    STARTED,           // Remediation begun
    REMINDED,          // Reminder notification sent to customer
    TASK_CREATED,      // Launchpad task created, waiting for customer
    AUTO_COMPLETED,    // Auto-transferred (no customer action needed)
    COMPLETED,         // Customer completed task
    FAILED             // Remediation failed
}
