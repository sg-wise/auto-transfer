package com.transferwise.autotransfer.client.selfservice;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@RequiredArgsConstructor
public class RestSelfServiceClient implements SelfServiceClient {

	@Qualifier("selfServiceRestTemplate")
	private final RestTemplate restTemplate;

	private static final String CASE_ENDPOINT = "/cases?transferId={transferId}&type={type}";

	@Override
	public void openSelfServiceCase(Long transferId, Type selfServiceType, Object payload) {
		restTemplate.put(CASE_ENDPOINT, payload, transferId, selfServiceType.name());
	}
}
