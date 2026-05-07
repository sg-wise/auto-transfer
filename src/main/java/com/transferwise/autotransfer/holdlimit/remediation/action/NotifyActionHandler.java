package com.transferwise.autotransfer.holdlimit.remediation.action;

import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.RemediationStatus;
import com.transferwise.common.baseutils.clock.ClockHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Handles NotifyAction - sends notification to customer.
 * <p>
 * Stub implementation - actual notification sending to be added in future PR.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class NotifyActionHandler implements RemediationActionHandler<RemediationAction.NotifyAction> {

    // TODO: Future PR - inject NotificationUtility

    @Override
    public BreachRemediation execute(HoldLimitBreach breach, BreachRemediation remediation, RemediationAction.NotifyAction action) {
        log.info("Executing NOTIFY action for breach {} with notification ID: {}",
            breach.getId(), action.getNotification().getNotificationId());

        // TODO: Future PR - send notification
        // notificationUtility.sendNotification(breach, remediation, action.getNotification());

        return remediation.toBuilder()
            .status(RemediationStatus.REMINDED)
            .notificationId(action.getNotification().getNotificationId())
            .lastNotifiedAt(Instant.now(ClockHolder.getClock()))
            .build();
    }

    @Override
    public Class<RemediationAction.NotifyAction> getSupportedActionClass() {
        return RemediationAction.NotifyAction.class;
    }
}