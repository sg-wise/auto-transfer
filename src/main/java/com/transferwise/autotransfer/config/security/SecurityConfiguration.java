package com.transferwise.autotransfer.config.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.config.annotation.web.configuration.EnableResourceServer;
import org.springframework.security.oauth2.config.annotation.web.configuration.ResourceServerConfigurer;
import org.springframework.security.oauth2.config.annotation.web.configurers.ResourceServerSecurityConfigurer;
import org.springframework.security.oauth2.provider.token.ResourceServerTokenServices;

@EnableGlobalMethodSecurity(securedEnabled = true, prePostEnabled = true)
@EnableResourceServer
@EnableWebSecurity
@Configuration
@RequiredArgsConstructor
public class SecurityConfiguration implements ResourceServerConfigurer {

    private final ResourceServerTokenServices tokenServices;

    @Override
    public void configure(final HttpSecurity http) throws Exception {
        http.cors()
                .and()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .and()
                .formLogin().disable()
                .httpBasic().disable()
                .rememberMe().disable()
                .logout().disable()

                .authorizeRequests()
                .antMatchers("/actuator", "/actuator/health", "/actuator/liveness", "/actuator/prometheus", "/actuator/info").permitAll()

                .antMatchers("/v*/twTasks/**").permitAll() // TODO: Add roles here

                .and()
                .authorizeRequests()
                .regexMatchers("/v[0-9]+/api-docs.*", ".*swagger.*", ".*self-check.*")
                .permitAll()
                .anyRequest().authenticated()
                .and()
                .csrf()
                .disable();
    }

    @Override
    public void configure(final ResourceServerSecurityConfigurer resources) {
        resources.tokenServices(tokenServices);
    }
}
