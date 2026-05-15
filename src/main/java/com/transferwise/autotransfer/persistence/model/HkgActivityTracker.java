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
 * Logs last MCA activity for Hong Kong profiles.
 * <p>
 * Used to detect 90-day inactivity breaches. Updated on every balance step event
 * (deposit, withdrawal, invest, divest).
 */
@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Table("hkg_activity_tracker")
public class HkgActivityTracker {

    @Id
    private Long profileId;

    private Instant lastActivityAt;

    private McaActivityType lastActivityType;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
