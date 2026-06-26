package com.transferwise.autotransfer.holdlimit.model;

import jakarta.validation.constraints.NotNull;

public record HoldLimitAutoConversionResult(
    @NotNull String quoteId,
    @NotNull Long conversionId
) {
}
