package com.transferwise.autotransfer.api.holdlimit;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record ScheduleRefundRequest(
    @NotNull Long transferIdToRefund,
    @NotNull Long balanceReservationId,
    @NotNull Instant runAfterTime,
    @NotNull UUID idempotencyId
) {
}
