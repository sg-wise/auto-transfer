package com.transferwise.autotransfer.persistence.model.holdlimitexceeded;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Column;

@Getter
@Builder(toBuilder = true)
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LaunchpadTask {

    @Id
    private Long id;

    @Column
    @NonNull
    private Long profileId;

    @Column
    private Long balanceReservationId;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Column
    private Instant closedAt;

    @Column
    private LaunchpadTaskClosingReason closingReason;

    @Column
    private String currency;

    @Column
    private BigDecimal amount;
}
