package com.transferwise.autotransfer.client.identity;

import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Service
@RequiredArgsConstructor
public class RestIdentityClient implements IdentityClient {

  private static final String SEARCH_USER_BY_EMAIL = "/api/v1/users/search";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("identityServiceWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  public Long getUserIdByEmail(String email) {
    return getUserByEmail(email)
        .map(UserDto::getUserId)
        .orElseThrow(() -> new IllegalArgumentException("Unable to get user for email"));
  }

  @Override
  public Optional<UserDto> getUserByEmail(String email) {
    log.info("[Identity] Get user id by email");

    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("IdentityService.getUserByEmail")
        .toContext()
        .execute(() -> webClient
            .post()
            .uri(SEARCH_USER_BY_EMAIL)
            .bodyValue(new GetUserByEmailRequest(email))
            .accept(MediaType.APPLICATION_JSON)
            .retrieve()
            .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
            .bodyToMono(UserDto.class)
        )
        .blockOptional();
  }
}
