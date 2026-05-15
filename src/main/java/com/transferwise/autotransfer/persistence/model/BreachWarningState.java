package com.transferwise.autotransfer.persistence.model;

import com.transferwise.common.domain.Country;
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
 * Manages warning notifications before breach occurs (pre-breach state).
 * <p>
 * Created when profile crosses warning threshold (76 days inactive for HK).
 * Updated when warning is sent. Status updated to COMPLETED/CANCELLED when cycle ends.
 * Multiple records can exist per profile over time (only one ACTIVE at a time).
 */
@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Table("breach_warning_state")
public class BreachWarningState {

    @Id
    private Long id;

    private Long profileId;

    private Country country;

    private ControlName controlName;

    private Status status;

    private String notificationHistory;  // JSONB stored as String

    private Instant nextWarningAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    /**
     * Status of breach warning state lifecycle.
     */
    public enum Status {
        ACTIVE,      // Currently tracking, can send warnings
        COMPLETED,   // Breach occurred, warning cycle complete
        CANCELLED    // Customer became active again, warning no longer needed
    }
}