package com.transferwise.autotransfer.api.holdlimit;

import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ScheduleAutoConversionRequest(
    @NotNull Long userId,
    @NotNull Long sourceBalanceId,
    @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal sourceAmount,
    @NotNull SiteCurrency sourceCurrency,
    @NotNull SiteCurrency targetCurrency,
    String transferId,
    @NotNull Instant runAfterTime,
    @NotNull UUID idempotencyId
) {
}
