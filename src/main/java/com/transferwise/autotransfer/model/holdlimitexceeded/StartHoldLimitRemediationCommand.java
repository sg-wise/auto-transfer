package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record StartHoldLimitRemediationCommand(
    @NotNull Long profileId,
    @NotNull BigDecimal launchpadTaskAmountValue,
    @NotNull SiteCurrency launchpadTaskAmountCurrency,
    Long transferId,
    Long depositEventBalanceId,
    Long depositEventGroupId,
    @NotNull String reservationIdempotencyId,
    boolean disableAutoTransfer) {
}
