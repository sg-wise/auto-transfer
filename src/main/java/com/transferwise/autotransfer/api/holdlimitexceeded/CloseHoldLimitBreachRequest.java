package com.transferwise.autotransfer.api.holdlimitexceeded;

import jakarta.validation.constraints.NotNull;

public record CloseHoldLimitBreachRequest(
    @NotNull Long targetRecipientId,
    @NotNull PublicHoldLimitBreachState state
) {}
