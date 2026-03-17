package com.transferwise.autotransfer.api.holdlimitexceeded;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record PublicHoldLimitBreach(
    Long id,
    Long profileId,
    BigDecimal amount,
    String currency,
    Instant createdAt,
    Instant updatedAt,
    PublicHoldLimitBreachClosingReason closingReason,
    PublicHoldLimitBreachState state
) {
}
