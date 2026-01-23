package com.transferwise.autotransfer.model.grouplimit;

import jakarta.validation.constraints.NotNull;
import reactor.util.annotation.NonNull;

public record MoveGroupExcessFundCommand(@NotNull Long profileId, Long balanceId, Long groupId) {
    public MoveGroupExcessFundCommand(@NonNull Long profileId, Long balanceId) {
        this(profileId, balanceId, null);
    }
}
