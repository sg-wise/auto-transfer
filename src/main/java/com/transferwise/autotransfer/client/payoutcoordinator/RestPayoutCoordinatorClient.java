package com.transferwise.autotransfer.client.payoutcoordinator;

import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class RestPayoutCoordinatorClient implements PayoutCoordinatorClient {

  private static final String FETCH_PAYOUT_INSTRUCTIONS_BY_FLOW = "/v1/payout-instructions/flow/{flowType}/{flowId}";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("payoutCoordinatorWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  @Override
  public List<PayoutInstructionDto> getPayoutInstructionsByFlow(FlowType flowType, Long flowId) {
    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("PayoutCoordinator.getPayoutInstructionsByFlow")
        .toContext()
        .execute(
            () -> webClient.get().uri(FETCH_PAYOUT_INSTRUCTIONS_BY_FLOW, flowType.name(), flowId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(new ParameterizedTypeReference<List<PayoutInstructionDto>>() {})
                .blockOptional()
                .orElse(Collections.emptyList())
        );
  }
}