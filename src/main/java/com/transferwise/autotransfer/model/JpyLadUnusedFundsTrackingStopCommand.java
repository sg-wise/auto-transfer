package com.transferwise.autotransfer.model;

import lombok.NonNull;

public record JpyLadUnusedFundsTrackingStopCommand(@NonNull Long profileId, @NonNull JpyLadUnusedFundsTrackingStopCommand.StopReason stopReason) {
    public enum StopReason {
        FUNDS_USED,
        NEW_RECEIVE
    }
}
