package com.transferwise.autotransfer.client.notification;

import com.transferwise.autotransfer.model.CreateMessageCommand;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@Slf4j
public class RestSelfServiceNotificationClient implements NotificationClient {

    private static final String SEND_NOTIFICATION_URL = "/notification/send";

    private final RestTemplate restTemplate;

    public RestSelfServiceNotificationClient(@Qualifier("selfServiceRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Override
    public void sendNotification(String notificationId, Long transferId, Long profileId) {
        try {
            log.info("Sending notification {} via self-service for transfer {}", notificationId, transferId);
            String sendNotificationUrl = UriComponentsBuilder.fromPath(SEND_NOTIFICATION_URL).toUriString();
            Notification notification = new Notification();
            notification.setNotificationId(notificationId);
            notification.setProfileId(profileId);
            notification.setTransferId(transferId);
            restTemplate.postForObject(sendNotificationUrl, notification, Notification.class);
        } catch (Exception e) {
            log.error("Sending notification {} failed for transfer {}", notificationId, transferId);
        }
    }

    @Override
    public void sendNotification(CreateMessageCommand createMessageCommand) {
        throw new IllegalStateException("no implementation, this should not be called.");
    }
}