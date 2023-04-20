package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.config.DeactivationConfig;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class MissingExcessMoneyRecipientNotificationPipeline {
    public static final Long MAX_EMAIL_TRIES = 3L;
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

    public void process(Long profileId, Long excessMoneyProfileId, SiteCurrency depositCurrency, long processingTriesCount) {
        log.info("[MISSING EXCESS MONEY RECIPIENT] Processing notification for profile {} try count {}", excessMoneyProfileId, processingTriesCount);
        List<ExcessMoneyTransfer> excessMoneyTransfers = excessMoneyTransferService.getExcessMoneyTransferList(profileId, depositCurrency);
        if (excessMoneyTransfers.isEmpty() || excessMoneyTransfers.stream().noneMatch(emt -> emt.getExcessMoney().getProfile().getId().equals(excessMoneyProfileId))) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] No excess money ready to be transferred for profile {}", excessMoneyProfileId);
            return;
        }
        ExcessMoneyTransfer excessMoneyTransfer = excessMoneyTransfers.stream().filter(emt -> emt.getExcessMoney().getProfile().getId().equals(excessMoneyProfileId)).findFirst().get();
        if (excessMoneyTransfer.getRecipientId() == null) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] start handle missingExcessMoneyRecipientException for profile {} " +
                "and excess money {}", excessMoneyProfileId, excessMoneyTransfer.getExcessMoney().getExcessAmount().getValue());
            handleMissingExcessMoneyRecipientEvent(excessMoneyProfileId, excessMoneyTransfer.getExcessMoney(), processingTriesCount);
            if (processingTriesCount < MAX_EMAIL_TRIES) {
                log.info("[MISSING EXCESS MONEY RECIPIENT] throwing missingExcessMoneyRecipientException for profile {} for retry", excessMoneyProfileId);
                throw new MissingExcessMoneyRecipientException(excessMoneyProfileId, excessMoneyTransfer.getExcessMoney());
            }
        }
    }

    private void handleMissingExcessMoneyRecipientEvent(Long profileId, ExcessMoney excessMoney, Long processingTriesCount) {
        Profile profile = excessMoney.getProfile();

        if (shouldDeactivate(processingTriesCount, excessMoney.getTriggeredRule().getDeactivationConfig())) {
            boolean deactivationSucceeded = true;
            try {
                balanceLimitService.performBalanceLimitDeactivationWithUser(profile.getId(), DeactivationReason.BALANCE_OVER_LIMIT_AUTOMATIC, excessMoney.getTriggeredRule().getProfileCountry());
                // TODO: call mcaDeactivate instead - balanceLimitService.mcaDeactivate(profile.getId(), excessMoney);
            } catch (DeactivationFailedException deactivationFailedException) {
                deactivationSucceeded = false;
            }

            log.info("[MISSING EXCESS MONEY RECIPIENT] Deactivation of profile {} succeeded:{}", profileId, deactivationSucceeded);
            sendSlackNotificationLimitReached(profile.getUserId(), profile.getId(), excessMoney.getTriggeredRule().getProfileCountry(), deactivationSucceeded);
        } else if (shouldRetry(processingTriesCount)) {
            notifyCustomerToCreateExternalAccount(profile, excessMoney, processingTriesCount);
            throw new MissingExcessMoneyRecipientException(profileId, excessMoney);
        }
    }

    private boolean shouldDeactivate(Long processingTriesCount, DeactivationConfig deactivationConfig) {
        return processingTriesCount > MAX_EMAIL_TRIES && DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION.equals(deactivationConfig);
    }

    private boolean shouldRetry(Long processingTriesCount) {
        return processingTriesCount <= MAX_EMAIL_TRIES;
    }

    private void notifyCustomerToCreateExternalAccount(Profile profile, ExcessMoney excessMoney, long processingTriesCount) {
        CreateMessageCommand command = notificationHandlerService.getCreateExternalAccountNotificationCommand(profile, excessMoney);

        log.info("[MISSING EXCESS MONEY RECIPIENT] - starting - create external account email & push notification for customer " +
            "with profile id {} try {} payload {}", profile.getId(), processingTriesCount, command.getPayload());

        notificationClient.sendNotification(command);

        log.info("[MISSING EXCESS MONEY RECIPIENT] - done - created external account email & push notification for customer " +
            "with profile id {} try {} payload {}", profile.getId(), processingTriesCount, command.getPayload());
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
