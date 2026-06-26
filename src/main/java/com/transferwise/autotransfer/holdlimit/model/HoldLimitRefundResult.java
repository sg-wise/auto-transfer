package com.transferwise.autotransfer.holdlimit.model;

import jakarta.validation.constraints.NotNull;

public record HoldLimitRefundResult(
    @NotNull Long withdrawalTransactionId
) {
}
