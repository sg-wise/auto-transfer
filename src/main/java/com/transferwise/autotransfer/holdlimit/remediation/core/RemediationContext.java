package com.transferwise.autotransfer.holdlimit.remediation.core;

import com.transferwise.common.domain.Country;

import java.util.Optional;

/**
 * Read-only context provided to country remediation handlers.
 * <p>
 * Provides read operations for querying external accounts, preferences, balances, etc.
 * Country handlers use this to make decisions but CANNOT call write utilities directly.
 * <p>
 * Convention: Handlers should not autowire write utilities (BalanceReservationUtility,
 * LaunchpadTaskUtility) directly. Use this context for reads and return RemediationAction
 * for writes.
 */
public interface RemediationContext {

    // TODO: Future PR - Add read operations as needed:
    // Optional<ExternalBankAccount> getExternalAccount(Long profileId);
    // Optional<RemediationPreference> getPreference(Long profileId, Country country);
    // List<Balance> getEligibleBalances(Long profileId);
    // boolean isMcaActive(Long profileId);
}