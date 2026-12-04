package com.transferwise.autotransfer.service.messaging.notification;

import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@Component
@Profile({"production-kubernetes"})
@EnableConfigurationProperties(SlackProperties.class)
public class SlackNotificationService implements NotificationService {
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;
    private final SlackProperties slackProperties;

    public SlackNotificationService(
        @Qualifier("slackNotificationWebClient") WebClient webClient,
        ServiceCallManager serviceCallManager,
        SlackProperties slackProperties
    ) {
        this.webClient = webClient;
        this.serviceCallManager = serviceCallManager;
        this.slackProperties = slackProperties;
    }

	@Override
	@Async
	public void notify(String message) {
		if (!slackProperties.isEnabled()) {
			return;
		}
		Notification notification = Notification.builder()
				.username(slackProperties.getUserName())
				.channel(slackProperties.getChannel())
				.text(message)
				.build();
		notify(notification);
	}

	@Async
	public void notify(Notification notification) {
        try {
            serviceCallManager.createServiceCall()
                .endpointName("sendSlackNotification")
                .timeout(Duration.ofSeconds(30))
                .asIdempotent(false)
                .toContext()
                .execute(() -> webClient.post().uri("")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(notification)
                    .retrieve()
                    .toBodilessEntity())
                .block();
        } catch (RuntimeException exception) {
            // WebClient exceptions can contain the secret webhook URL.
            log.warn("Can't send Slack notification ({})", exception.getClass().getSimpleName());
        }
	}
}
