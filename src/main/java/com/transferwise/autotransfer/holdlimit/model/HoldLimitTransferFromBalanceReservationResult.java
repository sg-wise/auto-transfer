package com.transferwise.autotransfer.holdlimit.model;

import jakarta.validation.constraints.NotNull;

public record HoldLimitTransferFromBalanceReservationResult(
    @NotNull Long transferId
) {
}
