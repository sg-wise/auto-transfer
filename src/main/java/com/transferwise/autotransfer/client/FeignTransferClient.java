package com.transferwise.autotransfer.client;

import com.transferwise.transfer.api.command.CreateTransferCommand;
import com.transferwise.transfer.api.entity.TransferDto;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import org.springframework.cloud.netflix.feign.FeignClient;

import java.util.UUID;

@FeignClient(value = "transfer", configuration = FeignClientConfiguration.class, url = "${transfer.url}")
@Headers({
		"Content-Type: application/json",
		"Accept: application/json",
		"x-envoy-max-retries: 3",
		"x-envoy-retry-on: 5xx,gateway-error",
		"x-envoy-upstream-rq-timeout-ms: 2000",
})
interface FeignTransferClient {

	@RequestLine("POST /v2/transfers/")
	@Headers("X-idempotence-uuid: {uuid}")
	TransferDto create(@Param("uuid") UUID randomUuid, CreateTransferCommand transferCommand);
}
