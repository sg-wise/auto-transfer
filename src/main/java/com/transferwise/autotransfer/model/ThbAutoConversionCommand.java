package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ThbAutoConversionCommand(
    @NotNull Long profileId,
    @NotNull Long userId,
    @NotNull Long sourceBalanceId,
    @NotNull BigDecimal amount,
    @NotNull SiteCurrency currency,
    @NotNull String transferId
) {
}
