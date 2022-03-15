package com.transferwise.autotransfer.client.notification;

import com.transferwise.autotransfer.model.notification.CreateMessageCommand;

public interface INotificationServiceClient {
	void sendNotification(CreateMessageCommand createMessageCommand);
}
