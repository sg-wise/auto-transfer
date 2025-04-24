package com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.Instant;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class JpyDefaultHoldingLimitTrackingActivity {
    @Id
    @NotNull
    private Long id;

    @NotNull
    private Long userProfileId;

    @NotNull
    private Instant startedAt;

    private Long startedByTransactionId;

    private Long startedByStepId;

    private Instant stoppedAt;

    private String stopReason;

    private Instant notificationSentAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public enum stopReason {
        // Can potentially allow for other stop use cases here in the future e.g. address changed
        NEW_EVENT_OCCURRED,
        BALANCE_UNDER_LIMIT,
        LIMIT_RESET_DEFAULT
    }
}
