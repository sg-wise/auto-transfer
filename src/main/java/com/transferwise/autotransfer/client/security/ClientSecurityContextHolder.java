package com.transferwise.autotransfer.client.security;

import org.springframework.security.oauth2.client.DefaultOAuth2ClientContext;
import org.springframework.security.oauth2.client.OAuth2ClientContext;

public enum ClientSecurityContextHolder {
	INSTANCE_OAUTH_TOKEN,
	INSTANCE_JWT;

	private OAuth2ClientContext clientContext;

	ClientSecurityContextHolder() {
		this.clientContext = new DefaultOAuth2ClientContext();
	}

	public OAuth2ClientContext getClientContext() {
		return clientContext;
	}
}
