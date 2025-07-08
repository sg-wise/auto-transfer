package com.transferwise.autotransfer.service.messaging.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"staging-kubernetes", "customenvs", "sandbox-crp"})
@Slf4j
public class LogNotificationService implements NotificationService {

	private StringBuilder messages;

	public LogNotificationService() {
		messages = new StringBuilder();
	}

	@Override
	public void notify(String message) {
		String string = String.format("[Auto Transfer Notification]: %s", message);
		log.info(string);
		messages.append(string);
	}

	@Override
	public void notify(Notification notification) {
		log.info("[Auto Transfer Notification] username: {}, channel: {}, text: {}",
				notification.username,
				notification.channel,
				notification.text);
		messages.append(notification.text);
	}

	public String messages() {
		return messages.toString();
	}
}
