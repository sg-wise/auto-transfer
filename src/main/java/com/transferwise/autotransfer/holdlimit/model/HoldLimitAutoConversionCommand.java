package com.transferwise.autotransfer.holdlimit.model;

import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record HoldLimitAutoConversionCommand(
    @NotNull Long profileId,
    @NotNull Long userId,
    @NotNull Long sourceBalanceId,
    @NotNull BigDecimal amount,
    @NotNull SiteCurrency currency,
    @NotNull SiteCurrency targetCurrency,
    String transferId
) {
}
