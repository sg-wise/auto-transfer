package com.transferwise.autotransfer.infrastructure.pipeline;

import com.google.common.collect.ImmutableMap;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.event.v2.StepEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class MissingExcessMoneyRecipientNotificationPipeline implements AutoTransferPipeline<StepEvent> {

    public static final Long MAX_EMAIL_TRIES = 3L;

    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private INotificationServiceClient notificationClient;

    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;

    @Override
    public void process(StepEvent event, UUID transferId, long processingTriesCount) {
        if (event instanceof DepositEvent) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] Processing notification for profile {} try count {}", event.getProfileId(), processingTriesCount);
            processMissingExternalAccountNotificationEvent((DepositEvent) event, processingTriesCount);
        } else {
            log.error("[MISSING EXCESS MONEY RECIPIENT] Pipeline cannot process with this type of event for profile {} try count {} ", event.getProfileId(), processingTriesCount);
        }
    }

    public void processMissingExternalAccountNotificationEvent(DepositEvent event, long processingTriesCount) {
        ExcessMoneyTransfer excessMoneyTransfer = null;
        try {
            // check if excess money is still there and recipient is still missing
            excessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(event);
            if (excessMoneyTransfer == null) {
                log.info("[MISSING EXCESS MONEY RECIPIENT] No excess money ready to be transferred for profile {}", event.getProfileId());
            }
        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] start handle missingExcessMoneyRecipientException for profile {} " +
                "and excess money {}", event.getProfileId(), missingExcessMoneyRecipientException.getExcessMoney().getExcessAmount().getValue());
            handleMissingExcessMoneyRecipientEvent(event, missingExcessMoneyRecipientException.getExcessMoney(), processingTriesCount);
            if (processingTriesCount < MAX_EMAIL_TRIES) {
                log.info("[MISSING EXCESS MONEY RECIPIENT] throwing missingExcessMoneyRecipientException for profile {} for retry", event.getProfileId());
                throw missingExcessMoneyRecipientException;
            }
        }
    }

    private void handleMissingExcessMoneyRecipientEvent(DepositEvent event, ExcessMoney excessMoney, Long processingTriesCount) {
        try {
            Profile profile = profileClient.getProfileById(event.getProfileId());
            log.info("[MISSING EXCESS MONEY RECIPIENT] Start notification for profile {}, excess money {} try count {}", event.getProfileId(), excessMoney, processingTriesCount);
            notifyCustomerToCreateExternalAccount(profile, excessMoney, processingTriesCount);
            if (processingTriesCount.equals(MAX_EMAIL_TRIES)) {
                notifyMaxNotificationLimitReachedSlack(profile.getUserId(), event.getProfileId(), processingTriesCount, excessMoney.getTriggeredRule().getProfileCountry());
            }
        } catch (Exception exception) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] - failed to send create external account notification for customer with profile id {} " +
                "try count {} with exception {} ", event.getProfileId(), processingTriesCount, exception.getMessage());
            notifyFailureSlack(event.getProfileId());
        }
    }

    private void notifyMaxNotificationLimitReachedSlack(Long userId, Long profileId, long processingTriesCount, Country country) {
        String slackMessage = String.format(
            "Customer total balance has gone over limit and %d email notifications have been sent.\nPlease action on user account %s and profile ID %s",
            processingTriesCount,
            NotificationService.getFriendlyUserString(userId),
            NotificationService.getFriendlyProfileString(profileId));

        notificationService.notify(
            Notification.builder()
                .username("auto-transfer")
                .channel("#" + country.name().toLowerCase() + "-balance-limit-cs-handling")
                .text(slackMessage)
                .build());

        log.info("[MISSING EXCESS MONEY RECIPIENT] Slack notification sent to CS for user account {}, profile {}, try count {}", userId, profileId, processingTriesCount);
    }


    private void notifyFailureSlack(Long profileId) {
        String slackMessage = String.format(
            "Failed to send Missing excess money Recipient - create external account email & push notification for profile %d",
            profileId);
        notificationService.notify(slackMessage);
    }

    private void notifyCustomerToCreateExternalAccount(Profile profile, ExcessMoney excessMoney, long processingTriesCount) {
        MoneyValue excessAmount = excessMoney.getExcessAmount();
        ExcessMoneyRefundRule triggeredRule = excessMoney.getTriggeredRule();

        Map<String, Object> payload = ImmutableMap.of(
            "excessAmount", ImmutableMap.of(
                "amount", excessAmount.getValue(),
                "currency", excessAmount.getCurrency().getCode()
            )
        );

        log.info("[MISSING EXCESS MONEY RECIPIENT] - starting - create external account email & push notification for customer " +
            "with profile id {} try {} payload {}", profile.getId(), processingTriesCount, payload);

        CreateMessageCommand command = CreateMessageCommand.builder()
                .notificationId(triggeredRule.getMissingExcessRecipientNotificationId())
                .userId(profile.getUserId())
                .id(UUID.randomUUID().toString())
                .profileId(profile.getId())
                .payload(payload)
                .build();

        notificationClient.sendNotification(command);

        log.info("[MISSING EXCESS MONEY RECIPIENT] - done - created external account email & push notification for customer " +
            "with profile id {} try {} payload {}", profile.getId(), processingTriesCount, command.getPayload());
    }

}
