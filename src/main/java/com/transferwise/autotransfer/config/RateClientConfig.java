package com.transferwise.autotransfer.config;

import ee.tw.rate.api.v2.impl.RateContextFactoryV2;
import ee.tw.rate.core.SimpleRateClient;
import ee.tw.rate.core.SimpleRateClientContext;
import ee.tw.rate.core.impl.ClientProperties;
import ee.tw.rate.core.impl.config.IRateConfigApi;
import ee.tw.rate.core.impl.direct.IDirectRateApi;
import ee.tw.rate.core.impl.direct.IDirectRateHistoricalApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class RateClientConfig {

    @Profile("!integration")
    @Bean
    public SimpleRateClient rateClient(SimpleRateClientContext simpleRateClientContext) {
        return simpleRateClientContext.getClient();
    }

    @Profile({"production-kubernetes"})
    @Bean(initMethod = "blockUntilInitialized", destroyMethod = "close")
    public SimpleRateClientContext simpleRateClientContext(
            ClientProperties clientProperties,
            IDirectRateHistoricalApi directRateHistoricalApi,
            IRateConfigApi rateConfigApi) {
        return RateContextFactoryV2.createSimpleKafkaContext(clientProperties, directRateHistoricalApi, rateConfigApi);
    }

    @Profile({"staging-kubernetes", "development", "customenvs", "sandbox-crp"})
    @Bean(initMethod = "blockUntilInitialized", destroyMethod = "close")
    public SimpleRateClientContext simpleRestRateClientContext(
            ClientProperties clientProperties,
            IDirectRateApi directRateApi,
            IDirectRateHistoricalApi directRateHistoricalApi,
            IRateConfigApi rateConfigApi) {
        return RateContextFactoryV2.createSimpleRestContext(clientProperties, directRateApi, directRateHistoricalApi, rateConfigApi);
    }
}
