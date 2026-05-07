package com.transferwise.autotransfer.holdlimit.remediation.country.hk;

import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationAction;
import com.transferwise.autotransfer.holdlimit.remediation.core.CountryRemediationExecutor;
import com.transferwise.autotransfer.holdlimit.remediation.core.CountryRemediationHandler;
import com.transferwise.autotransfer.holdlimit.remediation.core.HoldLimitBreachTaskType;
import com.transferwise.autotransfer.holdlimit.remediation.core.RemediationContext;
import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import com.transferwise.common.domain.Country;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Hong Kong remediation handler.
 * <p>
 * Remediation strategy: Creates a launchpad task for customer to set up
 * external bank account and withdraw excess funds. Always requires customer
 * confirmation even if external account preference exists (90-day inactivity rules).
 */
@Service
@CountryRemediationExecutor(
    country = Country.HK,
    description = "Creates launchpad task for external bank account setup to withdraw excess funds"
)
@Slf4j
public class HongKongRemediationHandler implements CountryRemediationHandler {

    // TODO: Future PR - inject read services via context:
    // - ExternalBankAccountService to check preferences
    // - PreferenceService for customer preferences

    @Override
    public RemediationAction getRemediationAction(
        HoldLimitBreach breach,
        BreachRemediation remediation,
        RemediationContext context
    ) {
        log.info("Executing HK remediation for breach {} (profile: {})",
            breach.getId(), breach.getProfileId());

        // TODO: Future PR - check for existing preference
        // Optional<ExternalBankAccountPreference> preference = context.getExternalAccount(breach.getProfileId());

        // HK business customers: create launchpad task for external bank setup
        // Even if preference exists, customer must confirm due to 90-day inactivity rules
        List<HoldLimitBreachTaskType> taskOptions = List.of(HoldLimitBreachTaskType.EXTERNAL_BANK_ACCOUNT);

        // Generate launchpad task ID for idempotency
        UUID launchpadTaskId = UUID.randomUUID();

        log.info("Creating launchpad task for HK breach {} (profile: {}) with task ID: {} and options: {}",
            breach.getId(), breach.getProfileId(), launchpadTaskId, taskOptions);

        return RemediationAction.LaunchpadTaskAction.builder()
            .launchpadTaskId(launchpadTaskId)
            .availableTaskOptions(taskOptions)
            .build();
    }
}
