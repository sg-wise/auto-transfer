package com.transferwise.autotransfer.holdlimit.remediation.core;

import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationAction;
import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationActionHandler;
import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationActionHandlerRegistry;
import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.RemediationStatus;
import com.transferwise.autotransfer.persistence.repository.BreachRemediationRepository;
import com.transferwise.common.baseutils.clock.ClockHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Concrete orchestration service for remediation flow.
 * <p>
 * Replaces BaseRemediationExecutor abstract class. Delegates to country handlers
 * via CountryRemediationHandlerRegistry and executes the returned actions via
 * RemediationActionHandlerRegistry.
 * <p>
 * Flow:
 * <ol>
 * <li>Initialize BreachRemediation with STARTED status</li>
 * <li>Get country handler and ask what action to take (country handler generates UUIDs if needed)</li>
 * <li>Execute action via action handler (reserves balance if needed, uses provided UUIDs)</li>
 * <li>Persist final state</li>
 * </ol>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RemediationOrchestrationService {

    private final CountryRemediationHandlerRegistry countryHandlerRegistry;
    private final RemediationActionHandlerRegistry actionHandlerRegistry;
    private final BreachRemediationRepository breachRemediationRepository;
    private final RemediationContext context;

    // TODO: Future PR - inject BalanceReservationUtility for reservation before action execution

    @Transactional
    public BreachRemediation handleRemediation(HoldLimitBreach breach) {
        log.info("Starting remediation for breach {} (profile: {}, country: {})",
            breach.getId(), breach.getProfileId(), breach.getCountry());

        // Step 1: Get or create remediation record
        BreachRemediation remediation = breachRemediationRepository.findByHoldLimitBreachId(breach.getId())
            .orElseGet(() -> {
                log.info("No existing remediation found for breach {}, creating new one", breach.getId());
                BreachRemediation newRemediation = initializeRemediation(breach);
                return breachRemediationRepository.save(newRemediation);
            });

        log.info("Using remediation {} for breach {} with current status {}",
            remediation.getId(), breach.getId(), remediation.getStatus());

        // Step 2: Get country handler and ask what to do
        CountryRemediationHandler handler = countryHandlerRegistry.getHandler(breach.getCountry());
        RemediationAction action = handler.getRemediationAction(breach, remediation, context);

        // Step 3: Execute action
        remediation = executeAction(breach, remediation, action);

        // Step 4: Final save
        remediation = breachRemediationRepository.save(remediation);

        log.info("Remediation successful for breach {} with status {}", breach.getId(), remediation.getStatus());

        return remediation;
    }

    private BreachRemediation initializeRemediation(HoldLimitBreach breach) {
        return BreachRemediation.builder()
            .holdLimitBreachId(breach.getId())
            .status(RemediationStatus.STARTED)
            .remediationStartedAt(Instant.now(ClockHolder.getClock()))
            .deadline(breach.getDeadline())
            .build();
    }

    private <T extends RemediationAction> BreachRemediation executeAction(HoldLimitBreach breach, BreachRemediation remediation, T action) {
        // TODO: Future PR - reserve balance if needed for this action
        // Check if action has balanceReservationIdempotencyUuid (pattern match or reflection)
        // if (hasBalanceReservation(action)) {
        //     Long txnId = balanceReservationUtility.reserveBalance(breach, getBalanceReservationUuid(action));
        //     remediation = remediation.toBuilder()
        //         .balanceReservationIdempotencyUuid(getBalanceReservationUuid(action))
        //         .balanceReservationTransactionId(txnId)
        //         .build();
        //     remediation = breachRemediationRepository.save(remediation);
        // }

        // Execute action via appropriate handler
        log.info("Executing action {} for breach {}", action.getClass().getSimpleName(), breach.getId());
        RemediationActionHandler<T> handler = actionHandlerRegistry.getHandler(action);
        return handler.execute(breach, remediation, action);
    }
}
