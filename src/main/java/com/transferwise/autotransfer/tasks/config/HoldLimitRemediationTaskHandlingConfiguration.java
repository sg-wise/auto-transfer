package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.holdlimit.remediation.core.RemediationOrchestrationService;
import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.RemediationStatus;
import com.transferwise.autotransfer.persistence.repository.BreachDetectionRepository;
import com.transferwise.autotransfer.persistence.repository.BreachRemediationRepository;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor.ProcessResult.ResultCode;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.time.Instant;

/**
 * Configuration for hold limit remediation task handling with retry policy.
 * <p>
 * Configures tw-tasks framework to:
 * <ul>
 * <li>Retry failed remediation with exponential backoff</li>
 * <li>Max 10 attempts before giving up</li>
 * <li>Delay: 5 minutes initial, 4 hours max</li>
 * </ul>
 */
@Configuration
@Slf4j
@RequiredArgsConstructor
public class HoldLimitRemediationTaskHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final RemediationOrchestrationService remediationOrchestrationService;
    private final BreachDetectionRepository breachDetectionRepository;
    private final BreachRemediationRepository breachRemediationRepository;

    private static final Long MAX_TRIES = 10L;

    public final ITaskRetryPolicy taskRetryPolicy = new ExponentialTaskRetryPolicy()
        .setDelay(Duration.ofMinutes(5))
        .setMaxDelay(Duration.ofHours(4))
        .setMaxCount(MAX_TRIES);

    @Bean
    public ITaskHandler holdLimitRemediationTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(
            task -> TaskType.HOLD_LIMIT_REMEDIATION.name().equals(task.getType()),
            taskConfigurationHelper.buildSyncTaskProcessor(Long.class, (task, breachId) -> {
                try {
                    HoldLimitBreach breach = breachDetectionRepository.findById(breachId)
                        .orElseThrow(() -> new IllegalArgumentException("Breach not found: " + breachId));

                    BreachRemediation result = remediationOrchestrationService.handleRemediation(breach);

                    log.info("Remediation completed for breach {} with status {}", breachId, result.getStatus());
                    return ResultCode.DONE;

                } catch (Exception e) {
                    log.error("Error during remediation for breach {}: {}", breachId, e.getMessage(), e);
                    if (task.getProcessingTriesCount() >= MAX_TRIES) {
                        log.error("Max retries reached for breach {}. Manual intervention required.", breachId);

                        // Fetch and update existing remediation record to FAILED status
                        BreachRemediation existingRemediation = breachRemediationRepository.findByHoldLimitBreachId(breachId)
                            .orElseGet(() -> {
                                log.error("UNEXPECTED: No remediation record found for breach {} at max retries. Creating emergency FAILED record.",
                                    breachId);
                                return BreachRemediation.builder()
                                    .holdLimitBreachId(breachId)
                                    .remediationStartedAt(Instant.now(ClockHolder.getClock()))
                                    .build();
                            });

                        BreachRemediation failedRemediation = existingRemediation.toBuilder()
                            .status(RemediationStatus.FAILED)
                            .remediationCompletedAt(Instant.now(ClockHolder.getClock()))
                            .build();
                        breachRemediationRepository.save(failedRemediation);

                        return ResultCode.DONE;
                    }
                    return ResultCode.COMMIT_AND_RETRY;
                }
            }),
            taskRetryPolicy
        );
    }
}
