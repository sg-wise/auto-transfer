package com.transferwise.autotransfer.client.notification;

import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class KafkaNotificationClient implements INotificationServiceClient {

	private final IKafkaHelper kafkaHelper;

	private static final String CREATE_NOTIFICATION_MESSAGE_TOPIC = "notificationService.messages.create";

	public void sendNotification(CreateMessageCommand command) {
		log.info("Sending notification={} for profileId={}", command.getNotificationId(), command.getProfileId());
		kafkaHelper.sendTransactionalJsonMessage(CREATE_NOTIFICATION_MESSAGE_TOPIC, command, command.getId());
	}
}
