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

import static com.transferwise.autotransfer.config.ManagementConfig.MANAGEMENT_PATH;

@Configuration
@EnableWebSecurity
@EnableResourceServer
@EnableGlobalMethodSecurity(securedEnabled = true)
@Import(ClientSecurityConfiguration.class)
@Order(SecurityProperties.IGNORED_ORDER)
public class SecurityConfiguration extends ResourceServerConfigurerAdapter {

	private static final String DEVELOPER = "DEVEL";
	private static final String EDIT_SYSTEM_OPTIONS = "EDIT_SYSTEM_OPTIONS";

	@Autowired
	ResourceServerTokenServices tokenServices;

	@Override
	public void configure(final HttpSecurity http) throws Exception {
		http.authorizeRequests()
				.antMatchers(MANAGEMENT_PATH + "**").permitAll() //.hasAnyRole(DEVELOPER, EDIT_SYSTEM_OPTIONS)
				.regexMatchers("/health", "/(auto-transfer|autoTransfer)/ping", "/info").permitAll()
				.antMatchers("/v*/twTasks/**").permitAll()
				.and()
				.csrf()
				.disable();
	}

	@Override
	public void configure(final ResourceServerSecurityConfigurer config) {
		config.tokenServices(tokenServices);
	}
}
