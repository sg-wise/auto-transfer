package com.transferwise.autotransfer.persistence.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;

/**
 * Manages reminder notifications after breach occurs (post-breach state).
 * <p>
 * Created when remediation starts (after launchpad task creation).
 * Updated each time reminder is sent. Remains in database for audit trail.
 * 1-1 mapping with breach (no status needed).
 */
@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Table("breach_reminder_state")
public class BreachReminderState {

    @Id
    private Long id;

    private Long holdLimitBreachId;

    private String notificationHistory;  // JSONB stored as String

    private Instant nextReminderAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}