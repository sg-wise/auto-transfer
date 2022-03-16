package com.transferwise.autotransfer.utils;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.transferwise.fx.payment.json.SiteCurrencyModule;

public final class TestObjectMapper extends ObjectMapper {

    public static final ObjectMapper instance;

    static {
        instance = new TestObjectMapper();
    }

    public TestObjectMapper() {
        super();
        this.registerModule(new SiteCurrencyModule());
        this.registerModule(new JavaTimeModule());
        this.registerModule(new Jdk8Module());
        this.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        this.configure(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE, false);
        this.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }
}
