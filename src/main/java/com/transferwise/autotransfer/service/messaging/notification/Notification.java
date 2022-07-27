package com.transferwise.autotransfer.service.messaging.notification;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.EqualsAndHashCode;

@Builder
@EqualsAndHashCode
public class Notification {
	@JsonProperty("username")
	String username;

	@JsonProperty("text")
	String text;

	@JsonProperty("channel")
	String channel;
}
