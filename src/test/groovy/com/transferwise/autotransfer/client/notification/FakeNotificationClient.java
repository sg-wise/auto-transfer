package com.transferwise.autotransfer.client.notification;

import com.transferwise.autotransfer.model.CreateMessageCommand;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class FakeNotificationClient implements NotificationClient {

	@Override
	public void sendNotification(String notificationId, Long transferId, Long profileId) {
		log.info("[FAKE CLIENT] Notification {} was sent out to profile {}", notificationId, profileId);
	}

	public void sendNotification(CreateMessageCommand command) {
		log.info("[FAKE CLIENT] Notification {} was sent out to profile {} with command", command.getNotificationId(), command.getProfileId());
	}
}
