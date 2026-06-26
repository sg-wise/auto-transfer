package com.transferwise.autotransfer.api.holdlimit;

import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record CreateBalanceReservationRequest(
    @NotNull Long balanceId,
    @NotNull Long groupId,
    @NotNull SiteCurrency reservationCurrency,
    @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal reservationAmount,
    @NotBlank String reservationIdempotencyId
) {
}
