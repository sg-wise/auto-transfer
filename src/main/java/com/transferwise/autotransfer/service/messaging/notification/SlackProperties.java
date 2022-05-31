package com.transferwise.autotransfer.service.messaging.notification;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties("slack")
public class SlackProperties {
	private boolean enabled;
	private String url;
	private String channel;
	private String userName;
}
