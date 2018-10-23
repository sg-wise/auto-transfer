package com.transferwise.autotransfer.config.security;

import lombok.Data;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.token.grant.client.ClientCredentialsResourceDetails;
import org.springframework.security.oauth2.common.AuthenticationScheme;

import static com.google.common.collect.Lists.newArrayList;

@Configuration
@EnableConfigurationProperties(ClientSecurityConfiguration.BouncerOauth2Properties.class)
public class ClientSecurityConfiguration {

	@Qualifier("oAuth2ResourceDetails")
	public static ClientCredentialsResourceDetails bouncerJwtProtectedResource(BouncerOauth2Properties bouncerOauth2Properties) {
		ClientCredentialsResourceDetails jwtBouncerResource = bouncerProtectedResource(bouncerOauth2Properties);
		jwtBouncerResource.setAccessTokenUri(bouncerOauth2Properties.getJwtTokenUrl());
		return jwtBouncerResource;
	}

	@Qualifier("oAuth2JwtResourceDetails")
	public static ClientCredentialsResourceDetails bouncerProtectedResource(BouncerOauth2Properties bouncerOauth2Properties) {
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
	public static class BouncerOauth2Properties {
		private String tokenUrl;
		private String jwtTokenUrl;
		private String clientId;
		private String clientSecret;
	}
}
