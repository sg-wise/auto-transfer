package com.transferwise.autotransfer.config;

import ee.tw.rate.api.SimpleRateClient;
import ee.tw.rate.api.SimpleRateClientContext;
import ee.tw.rate.api.impl.ClientProperties;
import ee.tw.rate.api.impl.RateContextFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class RateClientConfig {

    @Bean
    @Profile("!integration")
    public SimpleRateClient rateClient(SimpleRateClientContext simpleRateClientContext) {
        return simpleRateClientContext.getClient();
    }

    @Profile({"production-kubernetes"})
    @Bean(initMethod = "blockUntilInitialized", destroyMethod = "close")
    public SimpleRateClientContext simpleRateClientContext(ClientProperties clientProperties) {
        return RateContextFactory.createSimpleKafkaContext(clientProperties);
    }

    @Profile({"staging-kubernetes", "development"})
    @Bean(initMethod = "blockUntilInitialized", destroyMethod = "close")
    public SimpleRateClientContext simpleRestRateClientContext(ClientProperties clientProperties) {
        return RateContextFactory.createSimpleRestContext(clientProperties);
    }

    @Bean
    public ClientProperties simpleRestRateClientProps(@Value("${rate.live.url}") String rateLiveUrl,
                                                      @Value("${rate.historical.url}") String rateHistoricalUrl,
                                                      @Value("${spring.kafka.bootstrap-servers}") String kafkaBootstrapServers) {
        ClientProperties clientProperties = new ClientProperties();
        clientProperties.setRateLiveUrl(rateLiveUrl);
        clientProperties.setRateHistoricalUrl(rateHistoricalUrl);
        clientProperties.setKafkaBootstrapServers(kafkaBootstrapServers);
        return clientProperties;
    }
}
