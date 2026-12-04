package com.transferwise.autotransfer.service.messaging.notification;

import com.transferwise.common.servicecomms.ServiceClientUsage;
import com.transferwise.common.servicecomms.webclient.HttpClientBuilderFactory;
import com.transferwise.common.servicecomms.webclient.WebClientBuilderFactory;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
@Profile("production-kubernetes")
public class SlackNotificationConfiguration {

    @Bean
    public WebClient slackNotificationWebClient(
        HttpClientBuilderFactory httpClientBuilderFactory,
        WebClientBuilderFactory webClientBuilderFactory,
        SlackProperties properties
    ) {
        var httpClient = httpClientBuilderFactory.builder("slackNotification", ServiceClientUsage.FOR_EXTERNAL_CALLS)
            .maxConnections(100)
            .connectTimeout(Duration.ofSeconds(5))
            .readTimeout(Duration.ofSeconds(30))
            .build();
        return webClientBuilderFactory.builder(ServiceClientUsage.FOR_EXTERNAL_CALLS, httpClient)
            .baseUrl(properties.getUrl())
            .build();
    }
}
