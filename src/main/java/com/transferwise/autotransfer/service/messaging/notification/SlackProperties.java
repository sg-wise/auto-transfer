package com.transferwise.autotransfer.service.messaging.notification;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("slack")
@Data
public class SlackProperties {
	private boolean enabled;
	private String url;
	private String channel;
	private String userName;
}
