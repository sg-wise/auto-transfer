package com.transferwise.autotransfer.holdlimit.remediation.action;

import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Handler for DeactivateAction - deactivates MCA when remediation fails.
 * <p>
 * Responsibilities:
 * - Deactivate the breach's source balance account
 * - Send optional notification
 * - Update remediation status to completed
 * - Handle deactivation failures
 */
@Slf4j
@Component
public class DeactivateActionHandler implements RemediationActionHandler<RemediationAction.DeactivateAction> {

    @Override
    public BreachRemediation execute(HoldLimitBreach breach, BreachRemediation remediation, RemediationAction.DeactivateAction action) {
        log.info("Executing DeactivateAction for breach={}, balanceId={}",
            breach.getId(), breach.getSourceBalanceId());

        // TODO: Task 10 - Implement MCA deactivation
        // 1. Deactivate breach.getSourceBalanceId() via balance service
        // 2. If action.getNotification() exists, send notification
        // 3. Update remediation status to completed
        // 4. Handle failures and return updated remediation

        throw new UnsupportedOperationException("DeactivateActionHandler not yet implemented");
    }

    @Override
    public Class<RemediationAction.DeactivateAction> getSupportedActionClass() {
        return RemediationAction.DeactivateAction.class;
    }
}