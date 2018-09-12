package com.transferwise.autotransfer.client.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.oauth2.client.token.grant.client.ClientCredentialsResourceDetails;
import org.springframework.security.oauth2.common.AuthenticationScheme;

import static com.google.common.collect.Lists.newArrayList;

@EnableConfigurationProperties(ClientSecurityConfiguration.BouncerOauth2Properties.class)
public class ClientSecurityConfiguration {

	static ClientCredentialsResourceDetails bouncerJwtProtectedResource(BouncerOauth2Properties bouncerOauth2Properties) {
		ClientCredentialsResourceDetails jwtBouncerResource = bouncerProtectedResource(bouncerOauth2Properties);
		jwtBouncerResource.setAccessTokenUri(bouncerOauth2Properties.getJwtTokenUrl());
		return jwtBouncerResource;
	}

	static ClientCredentialsResourceDetails bouncerProtectedResource(BouncerOauth2Properties bouncerOauth2Properties) {
		ClientCredentialsResourceDetails resource = new ClientCredentialsResourceDetails();
		resource.setId(bouncerOauth2Properties.getClientId());
		resource.setAccessTokenUri(bouncerOauth2Properties.getTokenUrl());
		resource.setClientId(bouncerOauth2Properties.getClientId());
		resource.setClientSecret(bouncerOauth2Properties.getClientSecret());
		resource.setGrantType("client_credentials");
		resource.setScope(newArrayList("read"));
		resource.setClientAuthenticationScheme(AuthenticationScheme.header);
		return resource;
	}

	@Data
	@ConfigurationProperties("transferwise.security.bouncer")
	static class BouncerOauth2Properties {
		private String tokenUrl;
		private String jwtTokenUrl;
		private String clientId;
		private String clientSecret;
	}
}
