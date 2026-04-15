package com.transferwise.autotransfer.client.profile;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.profile.interfaces.AssociatedUser;
import com.transferwise.profile.interfaces.Profile;
import java.time.Duration;
import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@Qualifier("non-cached")
@RequiredArgsConstructor
public class RestProfileClient implements ProfileClient {

  private static final String GET_PROFILE_BY_ID_URL = "/v1/profiles/{profileId}";
  private static final String GET_USER_PROFILES_URL = "/v1/users/{userId}/profiles";
  private static final String GET_DUPLICATE_PROFILES_BY_ID_URL = "/v1/profiles/{profileId}/duplicates";
    private static final String GET_ASSOCIATED_USERS_BY_ID_URL = "/v1/profiles/{profileId}/associated-users";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("profileWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  @Retryable(value = {Exception.class})
  public Profile getProfileById(Long profileId) {
    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("getProfileById")
        .toContext()
        .execute(
            () -> webClient.get().uri(GET_PROFILE_BY_ID_URL, profileId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> clientResponse.releaseBody().then(Mono.empty()))
                .bodyToMono(Profile.class)
                .onErrorMap(ProfileClientException::new)
                .blockOptional()
                .orElse(null)
        );
  }

  @Retryable(value = {Exception.class})
  public List<Profile> getUserProfiles(Long userId) {
    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("getUserProfiles")
        .toContext()
        .execute(
            () -> webClient.get().uri(GET_USER_PROFILES_URL, userId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> clientResponse.releaseBody().then(Mono.empty()))
                .bodyToMono(new ParameterizedTypeReference<List<Profile>>() {})
                .onErrorMap(ProfileClientException::new)
                .blockOptional()
                .orElse(List.of())
        );
  }

  @Retryable(value = {Exception.class})
  public List<Profile> getDuplicatesForProfile(Long profileId) {
    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("getDuplicatesForProfile")
        .toContext()
        .execute(
            () -> webClient.get().uri(GET_DUPLICATE_PROFILES_BY_ID_URL, profileId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(new ParameterizedTypeReference<List<Profile>>() {})
                .onErrorMap(ProfileClientException::new)
                .blockOptional()
                .orElse(List.of())
        );
    }

    @Retryable(value = {Exception.class})
    public List<AssociatedUser> getAssociatedUsers(Long profileId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("getAssociatedUsers")
            .toContext()
            .execute(
                () -> webClient.get().uri(GET_ASSOCIATED_USERS_BY_ID_URL, profileId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(new ParameterizedTypeReference<List<AssociatedUser>>() {})
                    .onErrorMap(ProfileClientException::new)
                    .blockOptional()
                    .orElse(List.of())
            );
    }
}
