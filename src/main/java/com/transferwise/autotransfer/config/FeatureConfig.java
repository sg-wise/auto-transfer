package com.transferwise.autotransfer.config;

import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import feign.okhttp.OkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeatureConfig {

    @Value("${feature.url}")
    private String featureServiceUrl;

    @Bean
    FeatureServiceClient featureServiceClient() {
        return new FeatureServiceClient(
                featureServiceUrl + "/api",
                new OkHttpClient()
        );
    }
}