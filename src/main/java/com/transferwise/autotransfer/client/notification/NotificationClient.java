package com.transferwise.autotransfer.client.notification;

public interface NotificationClient {
	public void sendNotification(String notificationId, Long transferId, Long profileId);
}
