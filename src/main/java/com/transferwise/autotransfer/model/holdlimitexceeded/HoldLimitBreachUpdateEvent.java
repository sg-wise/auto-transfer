package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachClosingReason;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachState;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record HoldLimitBreachUpdateEvent(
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