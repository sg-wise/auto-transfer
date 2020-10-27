package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.notifications.apiclient.clients.sqs.NotificationServiceSQSClient;
import com.transferwise.notifications.interfaces.command.message.CreateMessageCommand;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class MissingExcessMoneyRecipientNotificationPipeline implements AutoTransferPipeline<StepEvent> {
    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationServiceSQSClient notificationServiceClient;

    private static final String NOTIFICATION_TEMPLATE_ID = "sgd-psa-auto-notification";


    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;

    @Override
    public void process(StepEvent event, UUID transferId, Long processingTriesCount) {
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
                return;
            }
        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            log.info("[MISSING EXCESS MONEY RECIPIENT] start handle missingExcessMoneyRecipientException for profile {} " +
                    "and excess money {}", event.getProfileId(), missingExcessMoneyRecipientException.getExcessMoney().getValue());
            handleMissingExcessMoneyRecipientEvent(event, missingExcessMoneyRecipientException.getExcessMoney(), processingTriesCount);
            if( processingTriesCount < 3L) {
                log.info("[MISSING EXCESS MONEY RECIPIENT] throwing missingExcessMoneyRecipientException for profile {} for retry", event.getProfileId());
                throw missingExcessMoneyRecipientException;
            }
        }
    }

    private void handleMissingExcessMoneyRecipientEvent(DepositEvent event, MoneyValue excessMoney, Long processingTriesCount){
        try {
            Profile profile = profileClient.getProfileById(event.getProfileId());
            log.info("[MISSING EXCESS MONEY RECIPIENT] Start notification for profile {}, excess money {} try count {}", event.getProfileId(), excessMoney, processingTriesCount);
            notifyCustomerToCreateExternalAccount(profile, excessMoney, processingTriesCount);
            if( processingTriesCount == 3L) {
                notifyMaxNotificationLimitReachedSlack(event.getProfileId(), processingTriesCount);
            }
        } catch (Exception exception){
            log.info("[MISSING EXCESS MONEY RECIPIENT] - failed to send create external account notification for customer with profile id {} " +
                    "try count {} with exception {} ", event.getProfileId(), processingTriesCount, exception.getMessage());
            notifyFailureSlack(event.getProfileId());
        }
    }

    private void notifyMaxNotificationLimitReachedSlack(Long profileId, long processingTriesCount) {
        String slackMessage = String.format(
                    "Missing Excess money Recipient - create external account. " + processingTriesCount + " notifications sent to customer with profile %d",
                    profileId);
        notificationService.notify(slackMessage);
        log.info("[MISSING EXCESS MONEY RECIPIENT] slack notification event created for cs, for profile {} try count {}", profileId, processingTriesCount);
    }


    private void notifyFailureSlack(Long profileId) {
        String slackMessage = String.format(
                "Failed to send Missing excess money Recipient - create external account email & push notification for profile %d",
                profileId);
        notificationService.notify(slackMessage);
    }

    private void notifyCustomerToCreateExternalAccount(Profile profile, MoneyValue excessMoneyValue, long processingTriesCount) {
        Map<String, Object> excessAmount = new HashMap();
        excessAmount.put("amount", excessMoneyValue.getValue());
        excessAmount.put("currency", excessMoneyValue.getCurrency().getCode());

        Map<String, Object> payload = new HashMap();
        payload.put("excessAmount", excessAmount);

        log.info("[MISSING EXCESS MONEY RECIPIENT] - starting - create external account email & push notification for customer " +
                "with profile id {} try {} payload {}", profile.getId(), processingTriesCount, payload);

        CreateMessageCommand command = CreateMessageCommand
                .withRecipient(NOTIFICATION_TEMPLATE_ID, profile.getUserId())
                .id(generateUniqueID(NOTIFICATION_TEMPLATE_ID, profile.getId()))
                .profileId(profile.getId())
                .payload(payload)
                .build();

        notificationServiceClient.createMessage(command);
        log.info("[MISSING EXCESS MONEY RECIPIENT] - done - created external account email & push notification for customer " +
                "with profile id {} try {} payload {}", profile.getId(), processingTriesCount, command.getPayload());
    }

    private String generateUniqueID(String notificationTemplateId, Long profileId) {
        String seed = notificationTemplateId + "-" + profileId;
        return UUID.nameUUIDFromBytes(seed.getBytes()).toString();
    }

}
