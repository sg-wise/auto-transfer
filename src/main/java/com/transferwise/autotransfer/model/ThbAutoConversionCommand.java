package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public record ThbAutoConversionCommand(
    @NotNull Long profileId,
    @NotNull Long userId,
    @NotNull Long sourceBalanceId,
    @NotNull BigDecimal amount,
    @NotNull SiteCurrency currency,
    @NotNull String transferId,
    Long depositStepId,
    Instant depositEventTime
) {
    // TODO: Set depositStepId and depositEventTime as non-null after launch
    // Current nullable as tasks queued before deposit metadata was added still need to finish conversion.
    public ThbAutoConversionCommand(Long profileId, Long userId, Long sourceBalanceId, BigDecimal amount,
                                    SiteCurrency currency, String transferId) {
        this(profileId, userId, sourceBalanceId, amount, currency, transferId, null, null);
    }
}
