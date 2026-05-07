package com.transferwise.autotransfer.holdlimit.remediation.action;

import com.transferwise.autotransfer.holdlimit.remediation.core.HoldLimitBreachTaskType;
import lombok.Builder;
import lombok.Data;
import lombok.NonNull;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Sealed interface representing remediation actions.
 * <p>
 * Each action type has its own implementation class with only the fields it needs.
 * Country handlers create specific action instances with generated UUIDs when needed.
 * <p>
 * All action classes are defined in this single file for easy visibility and maintenance.
 * Required fields are marked with @NonNull for compile-time enforcement.
 */
public sealed interface RemediationAction
    permits RemediationAction.LaunchpadTaskAction, RemediationAction.NotifyAction, RemediationAction.AutoTransferAction, RemediationAction.DeactivateAction {

    /**
     * Action to create a launchpad task for customer action.
     * <p>
     * Country handler generates launchpadTaskId for idempotency.
     */
    @Data
    @Builder
    public static final class LaunchpadTaskAction implements RemediationAction {
        @NonNull private final UUID launchpadTaskId;
        @NonNull private final List<HoldLimitBreachTaskType> availableTaskOptions;
        private final NotificationDetails notification; // optional
        private final UUID balanceReservationIdempotencyUuid; // optional
    }

    /**
     * Action to send notification only (reminder, warning).
     */
    @Data
    @Builder
    public static final class NotifyAction implements RemediationAction {
        @NonNull private final NotificationDetails notification;
    }

    /**
     * Action to automatically transfer funds to external account.
     */
    @Data
    @Builder
    public static final class AutoTransferAction implements RemediationAction {
        @NonNull private final Long recipientId;
        private final NotificationDetails notification; // optional
        private final UUID balanceReservationIdempotencyUuid; // optional
    }

    /**
     * Action to deactivate MCA when remediation fails.
     */
    @Data
    @Builder
    public static final class DeactivateAction implements RemediationAction {
        private final NotificationDetails notification; // optional
    }

    /**
     * Notification details to send to customer.
     */
    @Data
    @Builder
    public static class NotificationDetails {
        @NonNull private String notificationId;
        @NonNull private Map<String, Object> payload; // Template variables
    }
}
