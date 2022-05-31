package com.transferwise.autotransfer.service.messaging.notification;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

@Builder
public class SlackNotification {
	@JsonProperty("username")
	String username;

	@JsonProperty("text")
	String text;

	@JsonProperty("channel")
	String channel;
}
