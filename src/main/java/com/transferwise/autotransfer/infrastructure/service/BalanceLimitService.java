package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balance.BalanceClientException;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.DeactivationConfig;
import com.transferwise.autotransfer.infrastructure.pipeline.DeactivationFailedException;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.wise.balance.interfaces.response.AccountResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
@RequiredArgsConstructor
public class BalanceLimitService {
    @Qualifier("cached")
    private final ProfileClient profileClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final MCADeactivationService mcaDeactivationService;
    private final NotificationHandlerService notificationHandlerService;
    private final INotificationServiceClient notificationClient;
    private final MCADeactivationLogService mcaDeactivationLogService;
    private final GetExcessMoney getExcessMoney;

    /**
     * MCA Deactivation is only done when certain criterias are hit
     * 1. SG & MY Personal or JP Personal/Business Profiles
     * 2. Balance is actually active
     * <p>
     * <p>
     * When mca deactivation is done, we need to add an entry into the table to know that we did it
     * and that we can reactivate these customers subsequently
     *
     * @param excessMoney profile to be MCA deactivated, combined with the amount in excess and the triggered rule
     */

    public void performDeactivationIfEligible(ExcessMoney excessMoney, boolean hasExternalAccount) {
        Profile profile = excessMoney.getProfile();

        if (!profileEligibleForDeactivation(profile)) {
            log.info("[BalanceLimitExceedDeactivationService] Profile {} does not fit criteria for activation", profile.getId());
            return;
        }

        Optional<AccountResponse> accountResponseOptional = balanceClient.getActiveAccount(profile.getId());

        if (accountResponseOptional.isEmpty() || !accountResponseOptional.get().isActive()) {
            log.info("[BalanceLimitService] Profile {}'s account response exists: {} or already deactivated", profile.getId(), accountResponseOptional.isPresent());
            return;
        }

        log.info("[BalanceLimitService] mcaDeactivating {}", profile.getId());
        performDeactivation(excessMoney, hasExternalAccount);
    }

    public void performDeactivation(ExcessMoney excessMoney, boolean hasExternalAccount) {
        try {
            Profile profile = excessMoney.getProfile();
            mcaDeactivationService.deactivate(profile.getId());
            mcaDeactivationLogService.log(profile.getId(), DEACTIVATE);

            CreateMessageCommand command = notificationHandlerService.buildNotificationCommandForMcaRestricted(excessMoney, hasExternalAccount);
            log.info("[BalanceLimitService] Sending deactivation notification {} to {}", command.getNotificationId(), profile.getId());
            notificationClient.sendNotification(command);
        } catch (BalanceClientException balanceClientException) {
            throw new DeactivationFailedException(balanceClientException.getMessage());
        }
    }

    /**
     * MCA deactivation is called through internal endpoint exposed to cumulative limit service based on breach assessment
     *
     * @param profileId profileId of the profile we want to deactivate
     */
    public void performDeactivation(Long profileId) {
        try {
            log.info("[BalanceLimitService] Deactivating MCA for {}", profileId);
            mcaDeactivationService.deactivate(profileId);
            mcaDeactivationLogService.log(profileId, DEACTIVATE);

        } catch (BalanceClientException balanceClientException) {
            throw new DeactivationFailedException(balanceClientException.getMessage());
        }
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

            Optional<AccountResponse> accountResponseOptional = balanceClient.getActiveAccount(profileId);

            if (accountResponseOptional.isEmpty() || accountResponseOptional.get().isActive()) {
                log.info("[BalanceLimitService] Profile {}'s account response exists: {} or already active", profileId, accountResponseOptional.isPresent());
                return false;
            }

            if (profileEligibleForDeactivation(profile) && getExcessMoney.exists(profileId)) {
                log.info("[BalanceLimitService] Profile {} has excess money", profileId);
                return false;
            }

        } catch (NullPointerException nullPointerException) {
            log.info("[BalanceLimitService] shouldMcaActivate check for {} failed with {}", profileId, nullPointerException.getMessage());
            return false;
        }

        return true;
    }

    /**
     * MCA immediate deactivation is only done when certain criteria are met
     * 1. profile has a balance that is already deactivated
     * 2. the deactivation was done by auto-transfer i.e latest entry in auto-transfer is deactivated
     * 3. Profile currently does not have excess money
     * 4. Profile does not have to wait for a buffer period for deactivation
     * <p>
     *
     * @param profileId profileId of the profile we want to mca deactivate
     */
    public boolean profileEligibleForshouldDeactivateImmediately(Long profileId) {
        Optional<AccountResponse> accountResponseOptional = balanceClient.getActiveAccount(profileId);

        if (accountResponseOptional.isEmpty() || accountResponseOptional.get().isActive() || !mcaDeactivationLogService.latestLogIsDeactivate(profileId)) {
            return false;
        }

        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId);
        return excessMoney.isPresent() && excessMoney.get().getTriggeredRule().getDeactivationConfig() != DeactivationConfig.END_OF_BUFFER_PERIOD;
    }

    private boolean profileEligibleForDeactivation(Profile profile) {
        Country profileCountry = Country.valueOf(profile.getAddress().getCountryIso2Code());

        return (List.of(SG, MY).contains(profileCountry) && ProfileType.PERSONAL == profile.getType()) ||
            JP == profileCountry;
    }
}

