package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.DeactivationConfig;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.UserDeactivationService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.security.v1.model.DeactivationReason;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.event.v2.StepEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
public class MissingExcessMoneyRecipientNotificationPipeline implements AutoTransferPipeline<StepEvent> {
    public static final Long MAX_EMAIL_TRIES = 3L;
    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;
    @Autowired
    private INotificationServiceClient notificationClient;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;
    @Autowired
    private UserDeactivationService userDeactivationService;
    @Autowired
    private NotificationHandlerService notificationHandlerService;

    @Override
    public void process(StepEvent event, UUID transferId, long processingTriesCount) {
        log.info("[MISSING EXCESS MONEY RECIPIENT] Processing notification for profile {} try count {}", event.getProfileId(), processingTriesCount);

        try {
            excessMoneyTransferService.getExcessMoneyTransfer((DepositEvent) event);
        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] Handling missing excess money recipient for profile {} try count {}", event.getProfileId(), processingTriesCount);
            handleMissingExcessMoneyRecipientEvent((DepositEvent) event, missingExcessMoneyRecipientException.getExcessMoney(), processingTriesCount);
        }
    }

    private void handleMissingExcessMoneyRecipientEvent(DepositEvent event, ExcessMoney excessMoney, Long processingTriesCount) {
        Profile profile = profileClient.getProfileById(event.getProfileId());

        if (shouldDeactivate(processingTriesCount, excessMoney.getTriggeredRule().getDeactivationConfig())) {
            boolean deactivationSucceeded = true;
            try {
                CreateMessageCommand command = notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, excessMoney.getTriggeredRule().getProfileCountry());
                userDeactivationService.deactivateAndNotify(profile, DeactivationReason.BALANCE_OVER_LIMIT_AUTOMATIC, command);
            } catch (DeactivationFailedException deactivationFailedException) {
                deactivationSucceeded = false;
            }

            log.info("[MISSING EXCESS MONEY RECIPIENT] Deactivation of profile {} succeeded:{}", event.getProfileId(), deactivationSucceeded);
            sendSlackNotificationLimitReached(profile.getUserId(), profile.getId(), excessMoney.getTriggeredRule().getProfileCountry(), deactivationSucceeded);
        } else if (shouldRetry(processingTriesCount)) {
            notifyCustomerToCreateExternalAccount(profile, excessMoney, processingTriesCount);
            throw new MissingExcessMoneyRecipientException(event.getProfileId(), excessMoney);
        }
    }

    private boolean shouldDeactivate(Long processingTriesCount, DeactivationConfig deactivationConfig) {
        return false;
//        return processingTriesCount > MAX_EMAIL_TRIES && DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION.equals(deactivationConfig);
    }

    private boolean shouldRetry(Long processingTriesCount) {
        return true;
//        return processingTriesCount <= MAX_EMAIL_TRIES;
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
