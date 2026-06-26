package com.transferwise.autotransfer.holdlimit.model;

import jakarta.validation.constraints.NotNull;

public record HoldLimitRefundCommand(
    @NotNull Long profileId,
    @NotNull Long transferIdToRefund,
    @NotNull Long balanceReservationId
) {
}
