package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.usersecurity.UserSecurityClient;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Predicate;

@Slf4j
@Service
@AllArgsConstructor
public class UserDeactivationService {
    private final INotificationServiceClient notificationClient;
    private final UserSecurityClient userSecurityClient;
    private final ISystemOptionService systemOptionService;

    public void deactivateAndNotify(Profile profile, DeactivationReason deactivationReason, CreateMessageCommand command) {
        userSecurityClient.addDeactivation(profile.getUserId(), deactivationReason);

        String allowedProfileIdsToBeSentNotification = systemOptionService.getStringValue(SystemOptions.ENABLE_NOTIFICATIONS_ON_DEACTIVATION_FOR_BALANCE_LIMIT, "");
        boolean toSendNotification = Arrays.stream(allowedProfileIdsToBeSentNotification.trim().split(",")).map(String::trim).filter(Predicate.not(String::isBlank)).anyMatch(allowProfileId -> Objects.equals(allowProfileId, profile.getId().toString()));
        if (toSendNotification) {
            notificationClient.sendNotification(command);
        }
    }
}
