package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;

import net.logstash.logback.argument.StructuredArgument;
import net.logstash.logback.argument.StructuredArguments;

public final class PartnerLoggingUtils {

    private PartnerLoggingUtils() {
        // Utility class
    }

    public static StructuredArgument kv(String key, Object value) {
        return StructuredArguments.kv(key, value);
    }

    public static StructuredArgument partnerIdKv(String partnerId) {
        return kv("partnerId", partnerId);
    }

    public static StructuredArgument profileIdKv(Long profileId) {
        return kv("profileId", profileId);
    }

    public static StructuredArgument taskIdKv(String taskId) {
        return kv("taskId", taskId);
    }
}
