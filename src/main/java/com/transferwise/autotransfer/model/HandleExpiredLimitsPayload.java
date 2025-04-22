package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.Builder;
import lombok.NonNull;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record HandleExpiredLimitsPayload(
    @NonNull Long profileId,
    @NonNull SiteCurrency currency,
    @NonNull LimitKey limitKey,
    @NonNull BigDecimal expiredLimitValue,
    @NonNull Instant expiredLimitCreationTime,
    @NonNull Instant expiredLimitExpirationTime) {
}
