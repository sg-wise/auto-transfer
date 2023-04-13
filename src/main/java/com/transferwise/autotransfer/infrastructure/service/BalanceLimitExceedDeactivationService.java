package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.MCADeactivationLog;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.transferwise.security.v1.model.DeactivationReason;
import com.wise.balance.interfaces.response.AccountResponse;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE;
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE;
import static com.transferwise.common.domain.Country.*;

@Service
@AllArgsConstructor
public class BalanceLimitExceedDeactivationService {
    @Qualifier("cached")
    private ProfileClient profileClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    @Autowired
    private UserDeactivationService userDeactivationService;
    @Autowired
    private MCADeactivationService mcaDeactivationService;
    @Autowired
    private NotificationHandlerService notificationHandlerService;
    @Autowired
    private INotificationServiceClient notificationClient;
    @Autowired
    private MCADeactivationLogService mcaDeactivationLogService;

    public void performBalanceLimitDeactivationWithUser(Long profileId, DeactivationReason deactivationReason, Country country) {
        Profile profile = profileClient.getProfileById(profileId);

        if (profile == null) {
            throw new ProfileNotFoundException(profileId);
        }

        userDeactivationService.deactivate(profileId, deactivationReason);

        CreateMessageCommand command = notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, country);
        notificationClient.sendNotification(command);
    }

    /**
     * MCA Deactivation is only done when certain criterias are hit
     * 1. SG & MY Personal or JP Personal/Business Profiles
     * 2. Balance is actually active
     * <p>
     * <p>
     * When mca deactivation is done, we need to add an entry into the table to know that we did it
     * and that we can reactivate these customers subsequently
     *
     * @param profileId profileId of the profile we want to mca deactivate
     */
    public void mcaDeactivate(Long profileId) {
        Profile profile = profileClient.getProfileById(profileId);

        if (profile == null) {
            throw new ProfileNotFoundException(profileId);
        }

        Optional<AccountResponse> accountResponseOptional = balanceClient.getActiveAccount(profileId);

        if (accountResponseOptional.isEmpty() || !accountResponseOptional.get().isActive()) {
            return;
        }

        if (profileFitsCriteria(profile)) {
            mcaDeactivationService.deactivate(profileId);
            mcaDeactivationLogService.log(profileId, DEACTIVATE);

            CreateMessageCommand command = notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, Country.valueOf(profile.getAddress().getCountryIso2Code()));
            notificationClient.sendNotification(command);
        }
    }

    /**
     * MCA Activation is only done when certain criteria are hit
     * 1. SG & MY Personal or JP Personal/Business Profiles
     * 2. Balance is actually deactivate
     * 3. Latest entry in auto-transfer is deactivated
     * <p>
     * In other words, we do not accidentally reactivate profiles unless auto-transfer was the one
     * who initiated the latest deactivation
     *
     * @param profileId profileId of the profile we want to mca activate
     */
    public void mcaActivate(Long profileId) {
        Profile profile = profileClient.getProfileById(profileId);

        if (profile == null) {
            throw new ProfileNotFoundException(profileId);
        }

        Optional<AccountResponse> accountResponseOptional = balanceClient.getActiveAccount(profileId);

        if (accountResponseOptional.isEmpty() || accountResponseOptional.get().isActive()) {
            return;
        }

        Optional<MCADeactivationLog> latestLog = mcaDeactivationLogService.getLatestLog(profileId);

        if (profileFitsCriteria(profile) && latestLog.isPresent() && DEACTIVATE.name().equals(latestLog.get().getActivationStatus())) {
            mcaDeactivationService.activate(profileId);
            mcaDeactivationLogService.log(profileId, ACTIVATE);
        }
    }

    private boolean profileFitsCriteria(Profile profile) {
        Country profileCountry = Country.valueOf(profile.getAddress().getCountryIso2Code());

        return (List.of(SG, MY).contains(profileCountry) && ProfileType.PERSONAL == profile.getType()) ||
            JP == profileCountry;
    }
}

