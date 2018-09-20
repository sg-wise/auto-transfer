package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.config.security.FeignJwtClientConfiguration;
import com.transferwise.transfer.api.command.CreateTransferCommand;
import com.transferwise.transfer.api.entity.TransferDto;
import feign.Headers;
import feign.RequestLine;
import org.springframework.cloud.openfeign.FeignClient;

@FeignClient(value = "transfer", configuration = FeignJwtClientConfiguration.class, url = "${transferwise.transferservice.baseUri}")
@Headers({
		"Content-Type: application/json",
		"Accept: application/json",
		"x-envoy-max-retries: 3",
		"x-envoy-retry-on: 5xx,gateway-error",
		"x-envoy-upstream-rq-timeout-ms: 2000",
})
public interface FeignTransferClient {

	@RequestLine("POST /v2/transfers/")
	@Headers("X-idempotence-uuid: {uuid}")
	TransferDto create(CreateTransferCommand transferCommand);
}
