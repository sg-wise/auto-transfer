package com.transferwise.autotransfer.service.messaging.notification;

public interface NotificationService {
	void notify(String message);
	void notify(Notification notification);

	static String getFriendlyUserString(long userId) {
		return String.format("<https://ninjas.transferwise.com/ninjas2/#/account/%d|%d>", userId, userId);
	}

	static String getPrefString(long userId) {
		return String.format("<https://ninjas.transferwise.com/ninjas2/#/account/%d|%s>", userId, "P" + (userId + 10_000));
	}

	static String getFriendlyTransferString(long transferId) {
		return String.format("<https://ninjas.transferwise.com/ninjas2/#/transfer/%d|%d>", transferId, transferId);
	}

	static String getFriendlyBankTransactionString(long bankTransactionId) {
		return String.format("<https://ninjas.transferwise.com/ninjas2/#/linking/link/?transactionId=%d|%d>", bankTransactionId, bankTransactionId);
	}

	static String getFriendlyProfileString(long profileId) {
		return String.format("<https://ninjas.transferwise.com/verify/profileVerify/%d|%d>", profileId, profileId);
	}
}
