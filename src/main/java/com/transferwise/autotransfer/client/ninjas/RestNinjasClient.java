package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.ninjas.interfaces.TagDto;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestNinjasClient implements NinjasClient {

  private static final String GET_USER_TAGS_URL = "/v1/account/{userId}/tags";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("ninjasWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  @Override
  public List<TagDto> getUserTags(long userId) {

    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("Ninjas.getUserTags")
        .toContext()
        .execute(
            () -> webClient.get().uri(GET_USER_TAGS_URL, userId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(new ParameterizedTypeReference<List<TagDto>>() {})
                .onErrorMap(NinjasClientException::new)
                .blockOptional()
                .orElse(Collections.emptyList())
        );
  }
}
