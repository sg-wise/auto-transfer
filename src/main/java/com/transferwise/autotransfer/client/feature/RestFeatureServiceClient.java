package com.transferwise.autotransfer.client.feature;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.feature.interfaces.dto.AssignmentDTO;

import java.time.Duration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestFeatureServiceClient implements FeatureServiceClient {

    private static final String GET_ASSIGNMENT_FOR_PROFILE_ENDPOINT = "/api/v1/features/{featureName}/assignment";
    private static final String POST_ASSIGNMENT_FOR_FEATURE = "/api/v2/features/{featureName}/assignments";

    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Qualifier("featureServiceWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;

    @Override
    public boolean isEnabledForProfile(String featureName, Long profileId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("FeatureClient.isEnabledForProfile")
            .toContext()
            .execute(
                () -> webClient.get()
                    .uri(GET_ASSIGNMENT_FOR_PROFILE_ENDPOINT, uriBuilder ->
                        uriBuilder
                            .queryParam("profileId", profileId)
                            .build(featureName)
                    )
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(AssignmentDTO.class)
                    .doOnError(err -> log.warn(
                        "An error occurred while getting data from feature service for feature {} and profileId {}",
                        featureName, profileId, err))
                    .blockOptional()
                    .map(AssignmentDTO::isEnabled)
                    .orElse(false)
            );
    }

    public boolean assignForProfile(String featureName, Long profileId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("FeatureClient.assignForProfile")
            .toContext()
            .execute(
                () -> webClient.post()
                    .uri(POST_ASSIGNMENT_FOR_FEATURE, uriBuilder ->
                        uriBuilder
                            .queryParam("profileId", profileId)
                            .build(featureName)
                    )
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(AssignmentDTO.class)
                    .doOnError(err -> log.warn(
                        "An error occurred while getting data from feature service for feature {} and profileId {}",
                        featureName, profileId, err))
                    .blockOptional()
                    .map(AssignmentDTO::isEnabled)
                    .orElse(false)
            );
    }

    public boolean assignForUser(String featureName, Long userId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("FeatureClient.assignForUser")
            .toContext()
            .execute(
                () -> webClient.post()
                    .uri(POST_ASSIGNMENT_FOR_FEATURE, uriBuilder ->
                        uriBuilder
                            .queryParam("userId", userId)
                            .build(featureName)
                    )
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(AssignmentDTO.class)
                    .doOnError(err -> log.warn(
                        "An error occurred while getting data from feature service for feature {} and userId {}",
                        featureName, userId, err))
                    .blockOptional()
                    .map(AssignmentDTO::isEnabled)
                    .orElse(false)
            );
    }
}
