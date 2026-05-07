package com.transferwise.autotransfer.holdlimit.remediation.core;

import com.transferwise.common.domain.Country;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry for country-specific remediation handlers.
 * <p>
 * Automatically discovers all CountryRemediationHandler beans at startup
 * and indexes them by country using @CountryRemediationExecutor annotation.
 */
@Component
@Slf4j
public class CountryRemediationHandlerRegistry {

    private final Map<Country, CountryRemediationHandler> handlers = new HashMap<>();

    public CountryRemediationHandlerRegistry(List<CountryRemediationHandler> allHandlers) {
        for (CountryRemediationHandler handler : allHandlers) {
            // Get the user (original) class, unwrapping any Spring proxy
            Class<?> handlerClass = ClassUtils.getUserClass(handler.getClass());

            // Find annotation on class hierarchy
            CountryRemediationExecutor annotation = AnnotationUtils.findAnnotation(handlerClass, CountryRemediationExecutor.class);

            if (annotation == null) {
                throw new IllegalStateException(
                    "CountryRemediationHandler " + handlerClass.getSimpleName() +
                    " must be annotated with @CountryRemediationExecutor");
            }

            Country country = annotation.country();

            // Check for duplicate
            if (handlers.containsKey(country)) {
                throw new IllegalStateException("Duplicate CountryRemediationHandler for country " + country);
            }

            handlers.put(country, handler);

            log.info("Registered handler for {}: {} - {}", country, handlerClass.getSimpleName(), annotation.description());
        }

        log.info("CountryRemediationHandlerRegistry initialized with {} handlers", handlers.size());
    }

    /**
     * Get handler for a country.
     *
     * @param country The country
     * @return The handler for the country
     * @throws IllegalStateException if no handler registered for country
     */
    public CountryRemediationHandler getHandler(Country country) {
        CountryRemediationHandler handler = handlers.get(country);
        if (handler == null) {
            throw new IllegalStateException("No remediation handler registered for country: " + country);
        }
        return handler;
    }
}