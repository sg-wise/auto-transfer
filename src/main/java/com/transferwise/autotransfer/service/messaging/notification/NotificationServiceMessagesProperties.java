package com.transferwise.autotransfer.service.messaging.notification;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(value = "notifications.messages")
public class NotificationServiceMessagesProperties {

    private String environment;
    private String awsToken;
    private String awsSecret;
}

