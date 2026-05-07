package com.transferwise.autotransfer.holdlimit.remediation.core;

import com.transferwise.common.domain.Country;
import org.springframework.stereotype.Component;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation for marking country-specific remediation handlers.
 * <p>
 * Classes annotated with this are automatically discovered and registered
 * in CountryRemediationHandlerRegistry at application startup.
 * <p>
 * Handlers should implement CountryRemediationHandler interface and focus
 * on decision logic only - not call write utilities directly.
 * <p>
 * Example:
 * <pre>
 * @Service
 * @CountryRemediationExecutor(
 *     country = Country.HK,
 *     description = "Creates launchpad task for external bank account setup"
 * )
 * public class HongKongRemediationHandler implements CountryRemediationHandler {
 *     @Override
 *     public RemediationAction getRemediationAction(...) {
 *         UUID taskId = UUID.randomUUID();
 *         return LaunchpadTaskAction.builder()
 *             .launchpadTaskId(taskId)
 *             .availableTaskOptions(taskOptions)
 *             .build();
 *     }
 * }
 * </pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Component
public @interface CountryRemediationExecutor {

    /**
     * The country this handler handles
     */
    Country country();

    /**
     * Description of the remediation strategy.
     * Used in logs and monitoring.
     */
    String description();
}