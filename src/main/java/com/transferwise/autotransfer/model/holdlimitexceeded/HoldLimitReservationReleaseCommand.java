package com.transferwise.autotransfer.model.holdlimitexceeded;

import jakarta.validation.constraints.NotNull;

public record HoldLimitReservationReleaseCommand(@NotNull Long profileId, @NotNull ReleaseReason reservationReleaseReason) {
    public enum ReleaseReason {
        ADDRESS_CHANGE,
        BELOW_HOLD_LIMIT
    }
}
