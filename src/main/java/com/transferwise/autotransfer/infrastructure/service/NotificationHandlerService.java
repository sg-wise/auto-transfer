package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.config.notification.warning.HoldLimitBreachedNotificationTemplate;
import com.transferwise.autotransfer.config.notification.restricted.McaRestrictedNotificationTemplate;
import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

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
}
