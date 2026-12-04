package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.config.DeactivationConfig;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;

import java.util.Optional;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MissingExcessMoneyRecipientNotificationPipeline {
    public static final Long MAX_EMAIL_TRIES = 1L;
    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;
    @Autowired
    private INotificationServiceClient notificationClient;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    private BalanceLimitService balanceLimitService;
    @Autowired
    private NotificationHandlerService notificationHandlerService;
    @Autowired
    private ISystemOptionService systemOptionService;

    public void process(Long profileId, Long excessMoneyProfileId, SiteCurrency depositCurrency, long processingTriesCount, boolean shouldDeactivateImmediately) {
        log.info("[MISSING EXCESS MONEY RECIPIENT] Processing notification for profile {} try count {}", excessMoneyProfileId, processingTriesCount);
        Optional<ExcessMoneyTransfer> maybeExcessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency);
        if (maybeExcessMoneyTransfer.isEmpty() || !maybeExcessMoneyTransfer.get().getExcessMoney().getProfile().getId().equals(excessMoneyProfileId)) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] No excess money ready to be transferred for profile {}", excessMoneyProfileId);
            return;
        }
        ExcessMoneyTransfer excessMoneyTransfer = maybeExcessMoneyTransfer.get();
        if (excessMoneyTransfer.getExcessMoney().getTriggeredRule().getProfileCountry() == Country.SG
            && !systemOptionService.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true)) {
            log.info("Singapore hold-limit remediation is disabled; skipping missing-account notification for profile {}", excessMoneyProfileId);
            return;
        }
        if (excessMoneyTransfer.getRecipientId() == null) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] start handle missingExcessMoneyRecipientException for profile {} " +
                "and excess money {}", excessMoneyProfileId, excessMoneyTransfer.getExcessMoney().getExcessAmount().getValue());
            handleMissingExcessMoneyRecipientEvent(excessMoneyProfileId, excessMoneyTransfer.getExcessMoney(), processingTriesCount, shouldDeactivateImmediately);
            if (processingTriesCount < MAX_EMAIL_TRIES && !shouldDeactivateImmediately) {
                log.info("[MISSING EXCESS MONEY RECIPIENT] throwing missingExcessMoneyRecipientException for profile {} for retry", excessMoneyProfileId);
                throw new MissingExcessMoneyRecipientException(excessMoneyProfileId, excessMoneyTransfer.getExcessMoney());
            }
        }
    }

    private void handleMissingExcessMoneyRecipientEvent(Long profileId, ExcessMoney excessMoney, Long processingTriesCount, Boolean shouldDeactivateImmediately) {
        Profile profile = excessMoney.getProfile();

        if (shouldDeactivateImmediately || hasMaxTriesExceededAndDeactivationOnMaxRetry(processingTriesCount, excessMoney.getTriggeredRule().getDeactivationConfig())) {
            boolean deactivationSucceeded = true;
            try {
                if (shouldDeactivateImmediately) {
                    balanceLimitService.performDeactivation(excessMoney, false);
                } else {
                    balanceLimitService.performDeactivationIfEligible(excessMoney, false);
                }
            } catch (DeactivationFailedException deactivationFailedException) {
                log.error("Deactivation for {} failed due to {}", profileId, deactivationFailedException.getMessage());
                deactivationSucceeded = false;
            }

            log.info("[MISSING EXCESS MONEY RECIPIENT] Deactivation of profile {} succeeded:{}", profileId, deactivationSucceeded);
            sendSlackNotificationLimitReached(profile.getUserId(), profile.getId(), excessMoney.getTriggeredRule().getProfileCountry(), deactivationSucceeded);
        } else if (shouldRetry(processingTriesCount)) {
            notifyCustomerToCreateExternalAccount(profile, excessMoney);
            throw new MissingExcessMoneyRecipientException(profileId, excessMoney);
        }
    }

    private boolean hasMaxTriesExceededAndDeactivationOnMaxRetry(Long processingTriesCount, DeactivationConfig deactivationConfig) {
        return processingTriesCount > MAX_EMAIL_TRIES && DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION.equals(deactivationConfig);
    }

    private boolean shouldRetry(Long processingTriesCount) {
        return processingTriesCount <= MAX_EMAIL_TRIES;
    }

    private void notifyCustomerToCreateExternalAccount(Profile profile, ExcessMoney excessMoney) {
        CreateMessageCommand command = notificationHandlerService.buildNotificationCommandForHoldLimitBreached(excessMoney, false);
        log.info("[MISSING EXCESS MONEY RECIPIENT] Sending hold limit breach notification {} to {}", command.getNotificationId(), profile.getId());
        notificationClient.sendNotification(command);
    }

    private void sendSlackNotificationLimitReached(Long userId, Long profileId, Country country, boolean deactivationSuccess) {
        String slackMessage = String.format(
            "Customer total balance has gone over limit and %d email notifications have been sent. Auto-Deactivation: %s.%nPlease action on user account %s and profile ID %s",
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
