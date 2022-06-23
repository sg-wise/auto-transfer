package com.transferwise.autotransfer.client.payoutcoordinator;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;

@Component
@RequiredArgsConstructor
public class RestPayoutCoordinatorClient implements PayoutCoordinatorClient {

	@Qualifier("payoutCoordinatorRestTemplate")
	private final RestTemplate restTemplate;

	private static final String FETCH_PAYOUT_INSTRUCTIONS_BY_FLOW = "/v1/payout-instructions/flow/{flowType}/{flowId}";

	@Override
	public List<PayoutInstructionDto> getPayoutInstructionsByFlow(FlowType flowType, Long flowId) {
		try {
			return restTemplate.exchange(
					FETCH_PAYOUT_INSTRUCTIONS_BY_FLOW,
					HttpMethod.GET,
					null,
					new ParameterizedTypeReference<List<PayoutInstructionDto>>() {},
					flowType.name(),
					flowId
			).getBody();
		} catch (HttpClientErrorException ex) {
			if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
				return Collections.emptyList();
			}
			throw ex;
		}
	}
}