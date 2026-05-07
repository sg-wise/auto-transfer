package com.transferwise.autotransfer.holdlimit.remediation.core;

import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationAction;
import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;

/**
 * Interface for country-specific remediation decision logic.
 * <p>
 * Countries implement this interface to decide what action to take for a breach.
 * They receive read-only context to query data and return a RemediationAction
 * describing what should happen.
 * <p>
 * Country handlers are discovered and invoked by RemediationOrchestrationService.
 * They should NOT call write utilities directly - the orchestrator handles execution.
 */
public interface CountryRemediationHandler {

    /**
     * Decide what remediation action to take for a breach.
     * <p>
     * Country handlers can query data via context (external accounts, preferences, etc.)
     * and return an action describing what should happen. The orchestrator executes
     * the action and handles all database updates.
     *
     * @param breach The breach to remediate
     * @param remediation The remediation record in STARTED status
     * @param context Read-only context for querying data
     * @return RemediationAction describing what should happen
     */
    RemediationAction getRemediationAction(
        HoldLimitBreach breach,
        BreachRemediation remediation,
        RemediationContext context
    );
}
