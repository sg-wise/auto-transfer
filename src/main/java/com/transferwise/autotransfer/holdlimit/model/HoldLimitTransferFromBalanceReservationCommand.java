package com.transferwise.autotransfer.holdlimit.model;

import jakarta.validation.constraints.NotNull;

public record HoldLimitTransferFromBalanceReservationCommand(
    @NotNull Long profileId,
    @NotNull Long recipientId,
    @NotNull Long balanceReservationId
) {
}
