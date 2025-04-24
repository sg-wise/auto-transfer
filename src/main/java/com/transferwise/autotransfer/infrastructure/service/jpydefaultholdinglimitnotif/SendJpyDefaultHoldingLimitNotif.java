package com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Service
public class SendJpyDefaultHoldingLimitNotif {
    private final INotificationServiceClient notificationServiceClient;

    private static final String TWO_MONTHS_NOTIFICATION_ID = "jpy-limit-2-months";
    private static final DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("MMMM dd, yyyy");
    private static final ZoneId zoneId = ZoneId.of("Asia/Tokyo");

    public SendJpyDefaultHoldingLimitNotif(INotificationServiceClient notificationServiceClient) {
        this.notificationServiceClient = notificationServiceClient;
    }

    public void execute(Long profileId, Instant expiryTime) {
        CreateMessageCommand createMessageCommand = CreateMessageCommand
            .builder()
            .notificationId(TWO_MONTHS_NOTIFICATION_ID)
            .profileId(profileId)
            .payload(Map.of("limit_reset_date", dateTimeFormatter.format(ZonedDateTime.ofInstant(expiryTime, zoneId))))
            .build();
        notificationServiceClient.sendNotification(createMessageCommand);
    }
}
