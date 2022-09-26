package com.transferwise.autotransfer.client.selfservice;

import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
@RequiredArgsConstructor
public class RestSelfServiceClient implements SelfServiceClient {

  private static final String CASE_ENDPOINT = "/cases?transferId={transferId}&type={type}";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("selfServiceWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  @Override
  public void openSelfServiceCase(Long transferId, Type selfServiceType, Object payload) {
    serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .endpointName("SelfServiceClient.openSelfServiceCase")
        .perTryTimeout(PER_TRY_TIMEOUT)
        .toContext()
        .execute(
            () -> webClient.put().uri(CASE_ENDPOINT, transferId, selfServiceType.name())
                .bodyValue(payload)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(Void.class)
                .block()
        );
  }
}
