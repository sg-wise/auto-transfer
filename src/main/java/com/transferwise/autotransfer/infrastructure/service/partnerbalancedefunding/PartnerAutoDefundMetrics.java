package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PartnerAutoDefundMetrics {

    private static final String PARTNER_DEFUND_TASK_SCHEDULER_CRON_JOB = "autoTransfer.partner.auto_defund_scheduler";
    private static final String PARTNER_DEFUND_SUCCESSFUL_DEFUNDING_COMPLETED = "autoTransfer.partner.successful_defunding_completed";
    private static final String PARTNER_DEFUND_UNNECESSARY_VIA_THRESHOLD = "autoTransfer.partner.unnecessary_defunding_via_threshold";
    private static final String PARTNER_DEFUND_FLOW_FAILED = "autoTransfer.partner.defund_flow_failed";

    private final MeterRegistry meterRegistry;

    public void incrementAutoDefundCronJobCreated(String partnerId, Long balanceId) {
        Counter.builder(PARTNER_DEFUND_TASK_SCHEDULER_CRON_JOB)
            .tag("status", "created")
            .tag("balanceId", String.valueOf(balanceId))
            .tag("partnerId", partnerId)
            .register(meterRegistry)
            .increment();
    }

    public void incrementAutoDefundCronJobFailure(String partnerId, Long balanceId) {
        Counter.builder(PARTNER_DEFUND_TASK_SCHEDULER_CRON_JOB)
            .tag("status", "failed")
            .tag("balanceId", String.valueOf(balanceId))
            .tag("partnerId", partnerId)
            .register(meterRegistry)
            .increment();
    }

    public void incrementSuccessfulDefundingCompleted(String partnerId, Long balanceId) {
        Counter.builder(PARTNER_DEFUND_SUCCESSFUL_DEFUNDING_COMPLETED)
            .tag("balanceId", String.valueOf(balanceId))
            .tag("partnerId", partnerId)
            .register(meterRegistry)
            .increment();
    }

    public void incrementUnnecessaryDefundingViaThreshold(String partnerId, Long balanceId) {
        Counter.builder(PARTNER_DEFUND_UNNECESSARY_VIA_THRESHOLD)
            .tag("balanceId", String.valueOf(balanceId))
            .tag("partnerId", partnerId)
            .register(meterRegistry)
            .increment();
    }

    public void incrementDefundFlowFailed(String partnerId, Long balanceId) {
        Counter.builder(PARTNER_DEFUND_FLOW_FAILED)
            .tag("partnerId", partnerId)
            .tag("balanceId", String.valueOf(balanceId))
            .register(meterRegistry)
            .increment();
    }
}
