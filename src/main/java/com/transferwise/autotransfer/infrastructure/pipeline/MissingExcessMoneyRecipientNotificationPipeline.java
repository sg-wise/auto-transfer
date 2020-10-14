package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.notifications.apiclient.clients.sqs.NotificationServiceSQSClient;
import com.transferwise.notifications.interfaces.command.message.CreateMessageCommand;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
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
            processMissingExternalAccountNotificationEvent((DepositEvent) event, processingTriesCount);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processMissingExternalAccountNotificationEvent(DepositEvent event, long processingTriesCount) {
        ExcessMoneyTransfer excessMoneyTransfer = null;
        try {
            // check if excess money is still there and recipient is still missing
            excessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(event);
            if (excessMoneyTransfer == null) {
                log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", event.getProfileId());
                return;
            }
        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            handleMissingExcessMoneyRecipientEvent(event, missingExcessMoneyRecipientException.getExcessMoney().getValue(), processingTriesCount);
            if( processingTriesCount < 3L) {
                throw missingExcessMoneyRecipientException;
            }
        }
    }

    private void handleMissingExcessMoneyRecipientEvent(DepositEvent event, BigDecimal excessMoney, Long processingTriesCount){
        try {
            Profile profile = profileClient.getProfileById(event.getProfileId());
            notifyCustomerToCreateExternalAccount(profile, excessMoney, processingTriesCount);
            if( processingTriesCount == 3L) {
                notifyMaxNotificationLimitReachedSlack(event.getProfileId(), processingTriesCount);
            }
        } catch (Exception exception){
            log.info("Excess money - failed to send create external account notification " + processingTriesCount +
                    " for customer with profile id {}", event.getProfileId());
            notifyFailureSlack(event.getProfileId());
        }
    }

    private void notifyMaxNotificationLimitReachedSlack(Long profileId, long processingTriesCount) {
        String slackMessage = String.format(
                    "Excess money - create external account " + processingTriesCount + " notifications sent to customer with profile %d",
                    profileId);
        notificationService.notify(slackMessage);
    }


    private void notifyFailureSlack(Long profileId) {
        String slackMessage = String.format(
                "Failed to send excess money - create external account email & push notification for profile %d",
                profileId);
        notificationService.notify(slackMessage);
    }

    private void notifyCustomerToCreateExternalAccount(Profile profile, BigDecimal excessMoneyValue, long processingTriesCount) {
        log.info("Send excess money - create external account email & push notification " + processingTriesCount +
                " for customer with profile id {}", profile);

        CreateMessageCommand command = new CreateMessageCommand(
                generateUniqueID(NOTIFICATION_TEMPLATE_ID, profile.getId()),
                NOTIFICATION_TEMPLATE_ID,
                profile.getUserId(),
                profile.getId(),
                new HashMap<String, Object>() {
                    {
                        put("amount",excessMoneyValue);
                    }
                }
        );
        notificationServiceClient.createMessage(command);

    }

    private String generateUniqueID(String notificationTemplateId, Long profileId) {
        String seed = notificationTemplateId + "-" + profileId;
        return UUID.nameUUIDFromBytes(seed.getBytes()).toString();
    }

}
