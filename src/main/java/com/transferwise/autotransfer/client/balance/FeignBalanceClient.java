package com.transferwise.autotransfer.client.balance;

import com.transferwise.autotransfer.config.security.FeignJwtClientConfiguration;
import feign.Headers;
import org.springframework.cloud.openfeign.FeignClient;

@FeignClient(value = "balance", configuration = FeignJwtClientConfiguration.class)
@Headers({
		"x-envoy-max-retries: 3",
		"x-envoy-retry-on: 5xx,gateway-error",
		"x-envoy-upstream-rq-timeout-ms: 2000"
})
public interface FeignBalanceClient extends com.transferwise.balance.api.client.FeignBalanceClient {
}
