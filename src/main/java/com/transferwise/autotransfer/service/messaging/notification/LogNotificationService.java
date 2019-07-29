package com.transferwise.autotransfer.service.messaging.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"!production & !production-kubernetes"})
@Slf4j
public class LogNotificationService implements NotificationService {

	private StringBuilder stringBuilder;


	public LogNotificationService() {
		stringBuilder = new StringBuilder();
	}

	@Override
	public void notify(String message) {
		String string = String.format("[Auto Transfer Notification]: %s", message);
		log.info(string);
		stringBuilder.append(string);
	}

	public String messages() {
		return stringBuilder.toString();
	}
}
