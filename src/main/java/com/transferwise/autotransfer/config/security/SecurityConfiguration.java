package com.transferwise.autotransfer.config.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.config.annotation.web.configuration.EnableResourceServer;
import org.springframework.security.oauth2.config.annotation.web.configuration.ResourceServerConfigurerAdapter;
import org.springframework.security.oauth2.config.annotation.web.configurers.ResourceServerSecurityConfigurer;
import org.springframework.security.oauth2.provider.token.ResourceServerTokenServices;

@Configuration
@EnableWebSecurity
@EnableResourceServer
@EnableGlobalMethodSecurity
@Import(ClientSecurityConfiguration.class)
@Order(SecurityProperties.IGNORED_ORDER)
public class SecurityConfiguration extends ResourceServerConfigurerAdapter {

	@Autowired
	ResourceServerTokenServices tokenServices;

	@Override
	public void configure(final HttpSecurity http) throws Exception {
		http.authorizeRequests()
				.regexMatchers("/health", "/v1/twTasks/.*", "/(auto-transfer|autoTransfer)/ping", "/info").permitAll()
				.antMatchers("/v*/twTasks/**").hasAuthority("ROLE_DEVEL")
				.and()
				.csrf()
				.disable();
	}

	@Override
	public void configure(final ResourceServerSecurityConfigurer config) {
		config.tokenServices(tokenServices);
	}
}
