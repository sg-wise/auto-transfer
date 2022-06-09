package com.transferwise.autotransfer.util;

import com.google.common.collect.ImmutableMap;
import com.transferwise.common.baseutils.ExceptionUtils;
import org.slf4j.MDC;

import java.util.Map;
import java.util.concurrent.Callable;

public class LogUtil {

    public static <T> T wrap(String k1, String v1, final Callable<T> callable) {
        return wrap(ImmutableMap.of(k1, v1), callable);
    }

    public static <T> T wrap(String k1, String v1, String k2, String v2, final Callable<T> callable) {
        return wrap(ImmutableMap.of(k1, v1, k2, v2), callable);
    }

    public static <T> T wrap(String k1, String v1, String k2, String v2, String k3, String v3, final Callable<T> callable) {
        return wrap(ImmutableMap.of(k1, v1, k2, v2, k3, v3), callable);
    }

    public static <T> T wrap(String k1, String v1, String k2, String v2, String k3, String v3, String k4, String v4, final Callable<T> callable) {
        return wrap(ImmutableMap.of(k1, v1, k2, v2, k3, v3, k4, v4), callable);
    }

    public static <T> T wrap(final Map<String, String> context, final Callable<T> callable) {
        Map<String, String> previous = MDC.getCopyOfContextMap();
        try {
            if (context != null) {
                context.forEach(LogUtil::putIfNonNull);
            }
            return ExceptionUtils.doUnchecked(callable);
        } finally {
            if (previous == null) {
                MDC.clear();
            } else {
                MDC.setContextMap(previous);
            }
        }
    }

    private static void putIfNonNull(String k, String v) {
        if (v != null) {
            MDC.put(k, v);
        }
    }
}
