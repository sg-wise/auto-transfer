package com.transferwise.autotransfer.client.notification;

import com.transferwise.autotransfer.model.CreateMessageCommand;
import com.transferwise.tasks.impl.tokafka.IToKafkaSenderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class KafkaNotificationClient implements NotificationClient {

	private final IToKafkaSenderService messageSender;

	private static final String CREATE_NOTIFICATION_MESSAGE_TOPIC = "notificationService.messages.create";

	@Override
	public void sendNotification(String notificationId, Long transferId, Long profileId) {
		throw new IllegalStateException("no implementation, this should not be called.");
	}

	public void sendNotification(CreateMessageCommand command) {
		log.info("Sending notification={} for profileId={}", command.getNotificationId(), command.getProfileId());
		IToKafkaSenderService.SendMessageRequest messageRequest = new IToKafkaSenderService.SendMessageRequest();
		messageRequest.setPayload(command);
		messageRequest.setKey(command.getId());
		messageRequest.setTopic(CREATE_NOTIFICATION_MESSAGE_TOPIC);
		messageSender.sendMessage(messageRequest);
	}
}
