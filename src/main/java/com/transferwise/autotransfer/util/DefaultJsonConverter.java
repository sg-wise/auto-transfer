package com.transferwise.autotransfer.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.transferwise.common.baseutils.ExceptionUtils;
import com.transferwise.common.baseutils.jackson.JavaTimeModuleFactory;
import com.transferwise.common.baseutils.jackson.JsonConverter;

import java.util.Collections;
import java.util.List;

public class DefaultJsonConverter implements JsonConverter {
    private static final DefaultJsonConverter instance;
    private final ObjectMapper objectMapper;

    static {
        instance = new DefaultJsonConverter();
    }

    public static JsonConverter instance() {
        return instance;
    }

    public DefaultJsonConverter() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(JavaTimeModuleFactory.consistentMillisecondsTimeModule());
        objectMapper.registerModule(new Jdk8Module());
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        objectMapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
    }

    @Override
    public <T> T toObject(String json, Class<T> clazz) {
        if (json == null) {
            return null;
        }
        return ExceptionUtils.doUnchecked(() -> objectMapper.readerFor(clazz).readValue(json));
    }

    @Override
    public <T> T toObject(byte[] json, Class<T> clazz) {
        if (json == null) {
            return null;
        }
        return ExceptionUtils.doUnchecked(() -> objectMapper.readerFor(clazz).readValue(json));
    }

    @Override
    public String fromObject(Object o) {
        if (o == null) {
            return null;
        }
        return ExceptionUtils.doUnchecked(() -> objectMapper.writer().writeValueAsString(o));
    }

    @Override
    public byte[] fromObjectToBytes(Object o) {
        if (o == null) {
            return null;
        }
        return ExceptionUtils.doUnchecked(() -> objectMapper.writer().writeValueAsBytes(o));
    }

    @Override
    public <T> List<T> toList(String json, TypeReference<List<T>> tRef) {
        if (json == null) {
            return Collections.emptyList();
        }
        return ExceptionUtils.doUnchecked(() -> objectMapper.readValue(json, tRef));
    }

    @Override
    public <T> List<T> toList(byte[] json, TypeReference<List<T>> tRef) {
        if (json == null) {
            return Collections.emptyList();
        }
        return ExceptionUtils.doUnchecked(() -> objectMapper.readValue(json, tRef));
    }
}
