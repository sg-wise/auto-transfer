package com.transferwise.autotransfer.client.profile;

import com.transferwise.autotransfer.config.security.FeignJwtClientConfiguration;
import com.transferwise.profile.client.ProfileClient;
import feign.Headers;
import org.springframework.cloud.openfeign.FeignClient;

@FeignClient(
		value = "profile",
		url = "${profile.url}",
		configuration = FeignJwtClientConfiguration.class
)
@Headers({
		"x-envoy-max-retries: 3",
		"x-envoy-retry-on: 5xx,gateway-error",
		"x-envoy-upstream-rq-timeout-ms: 2000"
})
public interface FeignProfileClient extends ProfileClient {
}
