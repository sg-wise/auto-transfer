package com.transferwise.autotransfer.holdlimit.remediation.action;

import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Handler for LaunchpadTaskAction - creates launchpad tasks for customer action.
 * <p>
 * Responsibilities:
 * - Create launchpad task with provided UUID (idempotent)
 * - Store task options in remediation record
 * - Create balance reservation if needed
 * - Send optional notification
 * - Handle task creation failures
 */
@Slf4j
@Component
public class LaunchpadTaskActionHandler implements RemediationActionHandler<RemediationAction.LaunchpadTaskAction> {

    @Override
    public BreachRemediation execute(HoldLimitBreach breach, BreachRemediation remediation, RemediationAction.LaunchpadTaskAction action) {
        log.info("Executing LaunchpadTaskAction for breach={}, launchpadTaskId={}",
            breach.getId(), action.getLaunchpadTaskId());

        // TODO: Task 10 - Implement launchpad task creation
        // 1. Create launchpad task with action.getLaunchpadTaskId()
        // 2. If action.getBalanceReservationIdempotencyUuid() exists, create balance reservation
        // 3. Update remediation.launchpadTaskId = action.getLaunchpadTaskId()
        // 4. Update remediation.availableTaskOptions = join(action.getAvailableTaskOptions())
        // 5. If action.getNotification() exists, send notification
        // 6. Handle failures and return updated remediation

        throw new UnsupportedOperationException("LaunchpadTaskActionHandler not yet implemented");
    }

    @Override
    public Class<RemediationAction.LaunchpadTaskAction> getSupportedActionClass() {
        return RemediationAction.LaunchpadTaskAction.class;
    }
}