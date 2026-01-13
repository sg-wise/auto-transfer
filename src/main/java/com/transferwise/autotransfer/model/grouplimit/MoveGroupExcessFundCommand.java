package com.transferwise.autotransfer.model.grouplimit;

import jakarta.validation.constraints.NotNull;
import reactor.util.annotation.NonNull;

public record MoveGroupExcessFundCommand(@NotNull Long profileId, @NotNull Long balanceId, Long groupId) {
    public MoveGroupExcessFundCommand(@NonNull Long profileId, @NotNull Long balanceId) {
        this(profileId, balanceId, null);
    }
}
