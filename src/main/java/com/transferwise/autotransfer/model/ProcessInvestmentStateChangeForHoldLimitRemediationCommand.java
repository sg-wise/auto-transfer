package com.transferwise.autotransfer.model;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record ProcessInvestmentStateChangeForHoldLimitRemediationCommand (
    @NotNull Long profileId,
    @NotNull Long balanceId,
    @NotNull String newState,
    @NotNull Instant changedAt
) {}
