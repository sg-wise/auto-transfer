package com.transferwise.autotransfer.infrastructure.watchdog;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MetricsTemplate {
    public static final String BALANCE_FALLBACK_ENTRY = "BalanceFallback";
    public static final String BALANCE_FALLBACK_SKIP = "BalanceFallbackSkip";
    public static final String BALANCE_FALLBACK_ERROR = "BalanceFallbackError";
    public static final String DREF_TOP_UP = "DRefTopUp";
    public static final String USER_NOT_ACTIVE = "UserNotActive";

    private final MeterRegistry meterRegistry;

    public void registerDepositIssueCounter(@NonNull String metricNameSuffix) {
        meterRegistry.counter("DepositIssueTransferPipeline." + metricNameSuffix).increment();
    }
}
