package com.transferwise.autotransfer.client.deactivation;

import com.transferwise.autotransfer.client.deactivation.model.DeactivationUserState;
import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
@AllArgsConstructor
public class RestDeactivationClient implements DeactivationClient {

    @Qualifier("deactivationWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;
    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Override
    public DeactivationUserState getUserState(Long userId) {
        var endpointName = "getUserState";

        return serviceCallManager.createServiceCall()
            .asIdempotent(true)
            .endpointName(endpointName)
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .toContext()
            .execute(() -> webClient.get()
                .uri("/v1/deactivation/user/{userId}/state", userId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .retrieve()
                .bodyToMono(DeactivationUserState.class)
            ).block();
    }
}

