package com.transferwise.autotransfer.api.holdlimit;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record CreateBalanceReservationRequest(
    Long balanceId,
    Long groupId,
    List<Long> allowedBalanceIds,
    @NotNull SiteCurrency reservationCurrency,
    @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal reservationAmount,
    @NotBlank String reservationIdempotencyId
) {

    @JsonIgnore
    @AssertTrue(message = "at least one of balanceId or allowedBalanceIds should be provided")
    public boolean isBalanceSourceProvided() {
        return balanceId != null || (allowedBalanceIds != null && !allowedBalanceIds.isEmpty());
    }
}
