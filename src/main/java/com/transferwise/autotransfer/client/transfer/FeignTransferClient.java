package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.config.security.FeignJwtClientConfiguration;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.transfer.api.command.CreateTransferCommand;
import com.transferwise.transfer.api.entity.TransferDto;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;

import java.util.UUID;

@FeignClient(value = "transfer", configuration = FeignJwtClientConfiguration.class, url = "http://public-transfer.envoy.tw.ee:10101")
@Headers({
		"Content-Type: application/json",
		"Accept: application/json",
		"x-envoy-max-retries: 3",
		"x-envoy-retry-on: 5xx,gateway-error",
		"x-envoy-upstream-rq-timeout-ms: 50000",
})
@Component
public interface FeignTransferClient {
	@RequestLine("POST /internal/v2/transfers/")
	@Headers("X-idempotence-uuid: {uuid}")
	PublicTransferDto createTransfer(@Param("uuid") UUID randomUuid,
			TransferCreationCommand depositCommand);

	@RequestLine("POST /v2/transfers/")
	@Headers("X-idempotence-uuid: {uuid}")
	TransferDto createTransfer(@Param("uuid") UUID randomUuid, CreateTransferCommand transferCommand);
}
