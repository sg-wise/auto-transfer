package com.transferwise.autotransfer.holdlimit.remediation.action;

import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;

/**
 * Interface for executing specific remediation actions.
 * <p>
 * Each action class (LaunchpadTaskAction, NotifyAction, etc.) has its own handler
 * implementation that executes the action and updates the remediation record accordingly.
 * <p>
 * Generic type T provides type safety - handlers receive the specific action type without casting.
 *
 * @param <T> The specific RemediationAction type this handler processes
 */
public interface RemediationActionHandler<T extends RemediationAction> {

    /**
     * Execute the action and return updated remediation record.
     *
     * @param breach The breach being remediated
     * @param remediation Current remediation state
     * @param action The action to execute (specific type T, no casting needed)
     * @return Updated remediation record with action results
     */
    BreachRemediation execute(HoldLimitBreach breach, BreachRemediation remediation, T action);

    /**
     * The action class this handler supports.
     *
     * @return The RemediationAction class this handler handles
     */
    Class<T> getSupportedActionClass();
}