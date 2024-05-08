package com.transferwise.autotransfer.config.security;

import lombok.experimental.UtilityClass;

@UtilityClass
public class Services {
    public static final String ASIA_GATEWAY = "asia-gateway";
    public static final String SELF_SERVICE = "self-service";

    // for use in tests only
    public static final String FORBIDDEN_SERVICE = "forbidden-service";
}
