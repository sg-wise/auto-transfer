package com.transferwise.autotransfer.api.holdlimit;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record ScheduleTransferFromBalanceReservationRequest(
    @NotNull Long recipientId,
    @NotNull Long balanceReservationId,
    @NotNull Instant runAfterTime,
    @NotNull UUID idempotencyId
) {
}
