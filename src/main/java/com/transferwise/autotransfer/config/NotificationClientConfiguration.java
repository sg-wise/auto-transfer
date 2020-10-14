package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.service.messaging.notification.NotificationServiceMessagesProperties;
import com.transferwise.notifications.apiclient.NotificationServiceApiClientBuilder;
import com.transferwise.notifications.apiclient.NotificationServiceEnvironment;
import com.transferwise.notifications.apiclient.clients.sqs.NotificationServiceSQSClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotificationClientConfiguration {

    @Bean
    public NotificationServiceSQSClient notificationServiceSQSClient(NotificationServiceMessagesProperties properties) {
        return new NotificationServiceApiClientBuilder()
                .withEnvironment(NotificationServiceEnvironment.valueOf(properties.getEnvironment()))
                .withAWSBasicAuth(properties.getAwsToken(), properties.getAwsSecret())
                .buildSQSApiClient();
    }
}
