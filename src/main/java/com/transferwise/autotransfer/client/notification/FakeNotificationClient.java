package com.transferwise.autotransfer.client.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!production")
public class FakeNotificationClient implements NotificationClient {

	public void sendNotification(String notificationId, Long transferId, Long profileId) {
		log.info("[FAKE CLIENT] Notification {} was sent out to profile {}", notificationId, profileId);
	}

}
