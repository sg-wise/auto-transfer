package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.Builder;
import lombok.NonNull;

import java.time.Instant;

@Builder
public record HandleExpiredLimitsPayload(@NonNull Long profileId, @NonNull SiteCurrency currency, @NonNull Instant limitExpirationTime, @NonNull
LimitKey limitKey) {
}
