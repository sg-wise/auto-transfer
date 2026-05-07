package com.transferwise.autotransfer.holdlimit.remediation.action;

import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Handler for AutoTransferAction - automatically transfers funds to external account.
 * <p>
 * Responsibilities:
 * - Create quote and transfer to recipientId
 * - Create balance reservation if needed
 * - Send optional notification
 * - Update remediation status on success/failure
 * - Handle transfer creation failures
 */
@Slf4j
@Component
public class AutoTransferActionHandler implements RemediationActionHandler<RemediationAction.AutoTransferAction> {

    @Override
    public BreachRemediation execute(HoldLimitBreach breach, BreachRemediation remediation, RemediationAction.AutoTransferAction action) {
        log.info("Executing AutoTransferAction for breach={}, recipientId={}",
            breach.getId(), action.getRecipientId());

        // TODO: Task 10 - Implement auto-transfer creation
        // 1. If action.getBalanceReservationIdempotencyUuid() exists, create balance reservation
        // 2. Create quote and transfer to action.getRecipientId()
        // 3. If action.getNotification() exists, send notification
        // 4. Update remediation status based on transfer result
        // 5. Handle failures and return updated remediation

        throw new UnsupportedOperationException("AutoTransferActionHandler not yet implemented");
    }

    @Override
    public Class<RemediationAction.AutoTransferAction> getSupportedActionClass() {
        return RemediationAction.AutoTransferAction.class;
    }
}