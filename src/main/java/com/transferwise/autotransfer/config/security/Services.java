package com.transferwise.autotransfer.config.security;

import lombok.experimental.UtilityClass;

@UtilityClass
public class Services {
    public static final String ASIA_GATEWAY = "asia-gateway";
    public static final String NOTIFICATION_SERVICE = "notification-service";
    public static final String SELF_SERVICE = "self-service";
    public static final String LINKING = "linking";
    public static final String MITIGATOR = "mitigator-service";
    public static final String MM_RULE_EXECUTOR = "mm-rule-executor";
    public static final String API_PARTNER_ORCHESTRATOR = "api-partner-orchestrator";
    public static final String PUBLIC_TRANSFER = "public-transfer";
    public static final String APAC_PARTNERS = "apac-partners";
    public static final String CUMULATIVE_LIMIT_SERVICE = "cumulative-limit-service";
    public static final String CRITICAL_COMMS = "critical-comms";
    public static final String INR_ORCHESTRATOR = "inr-orchestrator";

    // for use in tests only
    public static final String FORBIDDEN_SERVICE = "forbidden-service";
}
