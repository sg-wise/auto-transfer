package com.transferwise.autotransfer.service.messaging.notification;

import com.transferwise.rest.RestTemplateBuilder;
import com.transferwise.rest.httpclient.HttpClientBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Component
@Profile({"production-kubernetes"})
@EnableConfigurationProperties(SlackProperties.class)
public class SlackNotificationService implements NotificationService {
	private RestTemplate restTemplate;
	@Autowired
	private SlackProperties slackProperties;

	public SlackNotificationService() {
        restTemplate = RestTemplateBuilder.aBuilder()
            .withHttpClient(HttpClientBuilder.aBuilder().connectionTimeoutMs(5000).readTimeoutMs(30000).maxParallelConnections(100).build())
            .build();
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
			restTemplate.postForObject(slackProperties.getUrl(), notification, String.class);
		} catch (RestClientException re) {
			log.warn("Can't send Slack notification", re);
		}
	}
}
