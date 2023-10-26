package com.transferwise.autotransfer.config.notification;

import java.util.Map;

public record Notification(String notificationId, Map<String, Object> payload) {
}
