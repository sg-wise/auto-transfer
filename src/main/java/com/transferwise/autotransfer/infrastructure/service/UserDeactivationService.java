package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.usersecurity.UserSecurityClient;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@AllArgsConstructor
public class UserDeactivationService {
    private final INotificationServiceClient notificationClient;
    private final UserSecurityClient userSecurityClient;

    public void deactivateAndNotify(Profile profile, DeactivationReason deactivationReason, CreateMessageCommand command) {
        userSecurityClient.addDeactivation(profile.getUserId(), deactivationReason);
        notificationClient.sendNotification(command);
    }
}
