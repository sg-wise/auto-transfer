package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.config.DeactivationConfig;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;

import java.util.List;
import java.util.Optional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExcessMoneyTransferFailedPipeline {

    private static final Long MAX_EMAIL_TRIES = 1L;
    private static final String EXCESS_TRANSFER_FAILED_DEACTIVATION = "excess_transfer_failed_deactivation";
    private static final List<Country> COUNTRIES_TO_DEACTIVATE_ON_EXCESS_TRANSFER_FAILED = List.of(Country.SG, Country.MY);
    private final ExcessMoneyTransferService excessMoneyTransferService;
    private final NotificationHandlerService notificationHandlerService;
    private final INotificationServiceClient notificationClient;
    private final NotificationService notificationService;
    private final BalanceLimitService balanceLimitService;
    private final Features features;

    public void process(Long excessMoneyProfileId, SiteCurrency depositCurrency, Long processingTriesCount) {
        Optional<ExcessMoneyTransfer> maybeExcessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(excessMoneyProfileId, depositCurrency);
        if (maybeExcessMoneyTransfer.isEmpty() || !maybeExcessMoneyTransfer.get().getExcessMoney().getProfile().getId().equals(excessMoneyProfileId)) {
            log.info("[ExcessMoneyTransferFailedPipeline] No excess money found for profile {}", excessMoneyProfileId);
            return;
        }
        ExcessMoney excessMoney = maybeExcessMoneyTransfer.get().getExcessMoney();

        if (!COUNTRIES_TO_DEACTIVATE_ON_EXCESS_TRANSFER_FAILED.contains(excessMoney.getTriggeredRule().getProfileCountry())) {
            log.info("[ExcessMoneyTransferFailedPipeline] Not running pipeline for profile {}, country {}", excessMoneyProfileId, excessMoney.getTriggeredRule().getProfileCountry());
            return;
        }

        if (processingTriesCount <= MAX_EMAIL_TRIES) {
            notifyCustomerToWithdrawFunds(excessMoney, excessMoneyProfileId);
            throw new ExcessMoneyTransferFailedException("Notified customer to withdraw excess funds");
        } else if (DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION.equals(excessMoney.getTriggeredRule().getDeactivationConfig())) {
            deactivateCustomer(excessMoney, excessMoneyProfileId);
        }
    }

    private void notifyCustomerToWithdrawFunds(ExcessMoney excessMoney, Long profileId) {
        CreateMessageCommand command = notificationHandlerService.buildNotificationCommandForHoldLimitBreached(excessMoney, true);
        boolean featureEnabled = features.isEnabledForProfile(EXCESS_TRANSFER_FAILED_DEACTIVATION, profileId);
        log.info("[ExcessMoneyTransferFailedPipeline] Sending hold limit breach notification {} to {} profileCountry: {} featureEnabled: {}",
            command.getNotificationId(), profileId, excessMoney.getTriggeredRule().getProfileCountry(), featureEnabled);
        if (featureEnabled) {
            notificationClient.sendNotification(command);
        }
    }

    private void deactivateCustomer(ExcessMoney excessMoney, Long profileId) {
        boolean deactivationSucceeded = true;
        Profile profile = excessMoney.getProfile();
        boolean featureEnabled = features.isEnabledForProfile(EXCESS_TRANSFER_FAILED_DEACTIVATION, profileId);
        try {
            if (featureEnabled) {
                balanceLimitService.performDeactivationIfEligible(excessMoney, true);
            }
        } catch (DeactivationFailedException deactivationFailedException) {
            log.error("[ExcessMoneyTransferFailedPipeline] Deactivation for {} failed due to {}", profileId, deactivationFailedException.getMessage());
            deactivationSucceeded = false;
        }

        log.info("[ExcessMoneyTransferFailedPipeline] Deactivation of profile {} profileCountry: {} success:{} featureEnabled: {}",
            profileId, excessMoney.getTriggeredRule().getProfileCountry(), deactivationSucceeded, featureEnabled);
        if (featureEnabled) {
            sendSlackNotificationOnTransferFailedDeactivation(profile.getUserId(), profile.getId(), excessMoney.getTriggeredRule().getProfileCountry(), deactivationSucceeded);
        }
    }

    private void sendSlackNotificationOnTransferFailedDeactivation(Long userId, Long profileId, Country country, boolean deactivationSuccess) {
        String slackMessage = String.format(
            "Customer total balance has gone over limit and %d email notifications have been sent. Excess transfer failed. Auto-Deactivation: %s.%nPlease action on user account %s and profile ID %s",
            MAX_EMAIL_TRIES,
            deactivationSuccess ? "Succeeded" : "Failed",
            NotificationService.getFriendlyUserString(userId),
            NotificationService.getFriendlyProfileString(profileId));

        notificationService.notify(
            Notification.builder()
                .username("auto-transfer")
                .channel("#" + country.name().toLowerCase() + "-balance-limit-cs-handling")
                .text(slackMessage)
                .build());
    }
}
