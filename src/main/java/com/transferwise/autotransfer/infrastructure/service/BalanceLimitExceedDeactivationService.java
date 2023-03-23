package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class BalanceLimitExceedDeactivationService {
    @Qualifier("cached")
    private ProfileClient profileClient;
    @Autowired
    private UserDeactivationService userDeactivationService;
    @Autowired
    private MCADeactivationService mcaDeactivationService;
    @Autowired
    private NotificationHandlerService notificationHandlerService;
    @Autowired
    private INotificationServiceClient notificationClient;

    public void performBalanceLimitDeactivationWithUser(Long profileId, DeactivationReason deactivationReason, Country country) {
        Profile profile = profileClient.getProfileById(profileId);

        if (profile == null) {
            throw new ProfileNotFoundException(profileId);
        }

        userDeactivationService.deactivate(profileId, deactivationReason);

        CreateMessageCommand command = notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, country);
        notificationClient.sendNotification(command);
    }

    public void performBalanceLimitDeactivationWithMCA(Long profileId) {
        Profile profile = profileClient.getProfileById(profileId);

        if (profile == null) {
            throw new ProfileNotFoundException(profileId);
        }

        mcaDeactivationService.deactivate(profileId);

        CreateMessageCommand command = notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, Country.valueOf(profile.getAddress().getCountryIso2Code()));
        notificationClient.sendNotification(command);

        // TODO: Deactivate cards here in upcoming PR
    }

    public void performBalanceLimitActivationWithMCA(Long profileId) {
        Profile profile = profileClient.getProfileById(profileId);

        if (profile == null) {
            throw new ProfileNotFoundException(profileId);
        }

        mcaDeactivationService.activate(profileId);
        // TODO: Activate cards here in upcoming PR
    }
}

