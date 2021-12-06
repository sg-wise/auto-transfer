package com.transferwise.autotransfer.client.notification;

import com.transferwise.autotransfer.model.CreateMessageCommand;

public interface NotificationClient {
	void sendNotification(String notificationId, Long transferId, Long profileId);
	void sendNotification(CreateMessageCommand createMessageCommand);
}
