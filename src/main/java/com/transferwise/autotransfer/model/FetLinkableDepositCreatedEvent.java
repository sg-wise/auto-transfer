package com.transferwise.autotransfer.model;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record FetLinkableDepositCreatedEvent(
    Long profileId,
    Long depositStepId,
    Instant depositEventTime,
    String depositTransferId,
    Long depositBalanceId,
    BigDecimal depositAmount,
    String depositCurrency,
    Long conversionId,
    BigDecimal convertedAmount,
    String convertedCurrency
) {
}
