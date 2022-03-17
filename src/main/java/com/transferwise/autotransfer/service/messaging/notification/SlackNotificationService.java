package com.transferwise.autotransfer.service.messaging.notification;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.transferwise.common.http.HttpUtils;
import lombok.Builder;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.client.HttpClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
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

	@Autowired
	public SlackNotificationService() {
		HttpClient httpClient = HttpUtils.createNonHangingHttpClient(5000, 30000, 100);
		HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(httpClient);
		restTemplate =  new RestTemplate(factory);
	}

	@Override
	@Async
	public void notify(String message) {
		if (!slackProperties.isEnabled()) {
			return;
		}
		SlackNotification slackNotification = SlackNotification.builder()
				.username(slackProperties.getUserName())
				.channel(slackProperties.getChannel())
				.text(message)
				.build();
		notify(slackNotification);
	}

	private void notify(SlackNotification slackNotification) {
		try {
			restTemplate.postForObject(slackProperties.getUrl(), slackNotification, String.class);
		} catch (RestClientException re) {
			log.warn("Can't send Slack notification", re);
		}
	}
}

@Builder
class SlackNotification {
	@JsonProperty("username")
	String username;

	@JsonProperty("text")
	String text;

	@JsonProperty("channel")
	String channel;
}
