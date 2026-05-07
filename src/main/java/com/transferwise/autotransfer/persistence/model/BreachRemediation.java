package com.transferwise.autotransfer.persistence.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Entity representing the remediation lifecycle for a hold limit breach.
 */
@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Table("breach_remediation")
public class BreachRemediation {

    @Id
    private Long id;

    private Long holdLimitBreachId;
    private UUID balanceReservationIdempotencyUuid;
    private Long balanceReservationTransactionId;
    private UUID launchpadTaskId;
    private String availableTaskOptions;  // Comma-separated list of HoldLimitBreachTaskType
    private RemediationStatus status;
    private Instant remediationStartedAt;
    private Instant remediationCompletedAt;
    private Instant deadline;
    private Instant lastNotifiedAt;
    private String notificationId;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}