package com.transferwise.autotransfer.config;

import com.transferwise.bankstatements.client.autoconfiguration.GrpcAuthTokenProvider;
import com.transferwise.bouncer.client.webclient.core.TokenHolder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GrpcAuthTokenProviderConfiguration {

    @Bean
    public GrpcAuthTokenProvider grpcAuthTokenProviderConfiguration(TokenHolder tokenHolder) {
        return () -> tokenHolder.getToken().getAccessToken();
    }
}
