package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.config.notification.holdlimitexceeded.ActionRequiredToReleaseReservation;
import com.transferwise.autotransfer.config.notification.holdlimitexceeded.HoldLimitExceededBalanceReservationNotificationTemplate;
import com.transferwise.autotransfer.config.notification.restricted.McaRestrictedNotificationTemplate;
import com.transferwise.autotransfer.config.notification.warning.HoldLimitBreachedNotificationTemplate;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationHandlerService {
    public CreateMessageCommand buildNotificationCommandForMcaRestricted(ExcessMoney excessMoney, boolean hasExternalAccount) {
        McaRestrictedNotificationTemplate notificationTemplate = excessMoney.getTriggeredRule().getMcaRestrictedNotificationTemplate();
        Notification notification = notificationTemplate.fillWith(excessMoney, hasExternalAccount);

        Profile profile = excessMoney.getProfile();

        return CreateMessageCommand.builder()
            .notificationId(notification.notificationId())
            .userId(profile.getUserId())
            .id(UUID.randomUUID().toString())
            .profileId(profile.getId())
            .payload(notification.payload())
            .build();
    }

    public CreateMessageCommand buildNotificationCommandForHoldLimitBreached(ExcessMoney excessMoney, boolean hasExternalAccount) {
        HoldLimitBreachedNotificationTemplate notificationTemplate = excessMoney.getTriggeredRule().getHoldLimitBreachedNotificationTemplate();
        Notification notification = notificationTemplate.fillWith(excessMoney, hasExternalAccount);

        Profile profile = excessMoney.getProfile();

        return CreateMessageCommand.builder()
            .notificationId(notification.notificationId())
            .userId(profile.getUserId())
            .id(UUID.randomUUID().toString())
            .profileId(profile.getId())
            .payload(notification.payload())
            .build();
    }

    public CreateMessageCommand buildNotificationCommandForBalanceReservation(HoldLimitExceededBalanceReservationNotificationTemplate.HoldLimitExceededNotificationPayload payload) {
        Notification notification = new ActionRequiredToReleaseReservation().fillWith(payload);

        return CreateMessageCommand.builder()
            .notificationId(notification.notificationId())
            .id(UUID.randomUUID().toString())
            .profileId(payload.getProfileId())
            .userId(payload.getUserId())
            .payload(notification.payload())
            .build();
    }

    public CreateMessageCommand buildNotificationCommandForDeletingInvalidExternalAccount(Long profileId, Long userId, SiteCurrency externalAccountCurrency) {
        String notificationId = "myr-limit-external-account-deleted";
        Notification notification = new Notification(notificationId, Map.of("account_currency", externalAccountCurrency.getCode()));

        return CreateMessageCommand.builder()
            .notificationId(notificationId)
            .id(UUID.randomUUID().toString())
            .userId(userId)
            .profileId(profileId)
            .payload(notification.payload())
            .build();
    }

    public CreateMessageCommand buildNotificationCommandForMoveGroupExcessFunds(Long profileId, Long userId, BigDecimal excessAmount, SiteCurrency excessAmountCurrency, BigDecimal limitAmount, SiteCurrency limitAmountCurrency) {
        String notificationId = "young-explorer-account-limit-reached";
        Notification notification = new Notification(notificationId, Map.of("sweepAmount", new NotificationAmount(excessAmount, excessAmountCurrency), "regulatoryAmount", new NotificationAmount(limitAmount, limitAmountCurrency)));

        return CreateMessageCommand.builder()
            .notificationId(notificationId)
            .id(UUID.randomUUID().toString())
            .userId(userId)
            .profileId(profileId)
            .payload(notification.payload())
            .build();
    }

    public record NotificationAmount(BigDecimal amount, SiteCurrency currency) {
    }
}
