package com.transferwise.autotransfer.infrastructure.service.partnersmanagement;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PartnerAutoDefundMetrics {

    private static final String PARTNER_DEFUND_TASK_SCHEDULER_CRON_JOB = "autoTransfer.partner.auto_defund_scheduler";

    private final MeterRegistry meterRegistry;

    public void incrementAutoDefundCronJobCreated(String partnerId) {
        Counter.builder(PARTNER_DEFUND_TASK_SCHEDULER_CRON_JOB)
            .tag("status", "created")
            .tag("partnerId", partnerId)
            .register(meterRegistry)
            .increment();
    }

    public void incrementAutoDefundCronJobFailure(String partnerId) {
        Counter.builder(PARTNER_DEFUND_TASK_SCHEDULER_CRON_JOB)
            .tag("status", "failed")
            .tag("partnerId", partnerId)
            .register(meterRegistry)
            .increment();
    }
}
