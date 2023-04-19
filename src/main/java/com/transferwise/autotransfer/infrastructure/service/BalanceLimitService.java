package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.transferwise.security.v1.model.DeactivationReason;
import com.wise.balance.interfaces.response.AccountResponse;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE;
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE;
import static com.transferwise.common.domain.Country.JP;
import static com.transferwise.common.domain.Country.MY;
import static com.transferwise.common.domain.Country.SG;

@Slf4j
@Service
@AllArgsConstructor
public class BalanceLimitService {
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
    @Autowired
    private ExcessMoneyConditionService excessMoneyConditionService;

    public void performBalanceLimitDeactivationWithUser(Long profileId, DeactivationReason deactivationReason, Country country) {
        Profile profile = profileClient.getProfileById(profileId);
        Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);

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
        Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);

        if (!profileFitsCriteria(profile)) {
            log.info("[BalanceLimitExceedDeactivationService] Profile {} does not fit criteria for activation", profileId);
            return;
        }

        Optional<AccountResponse> accountResponseOptional = balanceClient.getActiveAccount(profileId);

        if (accountResponseOptional.isEmpty() || !accountResponseOptional.get().isActive()) {
            log.info("[BalanceLimitService] Profile {}'s account response exists: {} or already deactivated", profileId, accountResponseOptional.isPresent());
            return;
        }

        log.info("[BalanceLimitService] mcaDeactivating {}", profileId);
        mcaDeactivationService.deactivate(profileId);
        mcaDeactivationLogService.log(profileId, DEACTIVATE);

        CreateMessageCommand command = notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, Country.valueOf(profile.getAddress().getCountryIso2Code()));
        log.info("[BalanceLimitService] Sending deactivation notification {} to {}", command.getNotificationId(), profileId);
        notificationClient.sendNotification(command);
    }

    /**
     * MCA Activation is only done when certain criteria are hit
     * 1. SG & MY Personal or JP Personal/Business Profiles
     * 2. Balance is actually deactivate
     * 3. Latest entry in auto-transfer is deactivated
     * 4. Profile currently does not have excess money
     * <p>
     * In other words, we do not accidentally reactivate profiles unless auto-transfer was the one
     * who initiated the latest deactivation
     *
     * @param profileId profileId of the profile we want to mca activate
     */
    public void mcaActivate(Long profileId) {
        if (shouldMcaActivate(profileId)) {
            log.info("[BalanceLimitService] mcaActivating {}", profileId);
            mcaDeactivationService.activate(profileId);
            mcaDeactivationLogService.log(profileId, ACTIVATE);
        }
    }

    public boolean shouldMcaActivate(Long profileId) {
        try {
            if (profileId == null) {
                log.info("[BalanceLimitService] profileId is null - no op");
                return false;
            }
            if (!mcaDeactivationLogService.latestLogIsDeactivate(profileId)) {
                log.info("[BalanceLimitService] Profile {} Latest log isn't deactivated", profileId);
                return false;
            }

            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);

            if (!profileFitsCriteria(profile)) {
                log.info("[BalanceLimitService] Profile {} does not fit criteria for activation", profileId);
                return false;
            }

            Optional<AccountResponse> accountResponseOptional = balanceClient.getActiveAccount(profileId);

            if (accountResponseOptional.isEmpty() || accountResponseOptional.get().isActive()) {
                log.info("[BalanceLimitService] Profile {}'s account response exists: {} or already active", profileId, accountResponseOptional.isPresent());
                return false;
            }

            if (excessMoneyConditionService.hasExcessMoney(profileId)) {
                log.info("[BalanceLimitService] Profile {} has excess money", profileId);
                return false;
            }

        } catch (NullPointerException nullPointerException) {
            log.info("[BalanceLimitService] shouldMcaActivate check for {} failed with {}", profileId, nullPointerException.getMessage());
            return false;
        }

        return true;
    }

    private boolean profileFitsCriteria(Profile profile) {
        Country profileCountry = Country.valueOf(profile.getAddress().getCountryIso2Code());

        return (List.of(SG, MY).contains(profileCountry) && ProfileType.PERSONAL == profile.getType()) ||
            JP == profileCountry;
    }

}

