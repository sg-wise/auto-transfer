package com.transferwise.autotransfer.client.usersecurity;

import com.transferwise.autotransfer.infrastructure.pipeline.DeactivationFailedException;
import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.security.v1.cmd.CreateDeactivationCommand;
import com.transferwise.security.v1.model.DeactivationReason;
import com.transferwise.security.v1.response.DeactivationValue;

import java.time.Duration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@Service
@RequiredArgsConstructor
public class RestUserSecurityClient implements UserSecurityClient {
    private static final String DEACTIVATION_REASONS_ENDPOINT = "/v1/users/{userId}/deactivations";
    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Qualifier("userSecurityWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;

    public DeactivationValue addDeactivation(Long userId, DeactivationReason reason) {
        try {
            log.info("Deactivating user {}", userId);
            var command = new CreateDeactivationCommand(reason.toString());

            return serviceCallManager.createServiceCall()
                .timeout(TIMEOUT)
                .endpointName("accountDetailsCreate")
                .perTryTimeout(PER_TRY_TIMEOUT)
                .asIdempotent(false)
                .toContext()
                .execute(
                    () -> webClient.post().uri(DEACTIVATION_REASONS_ENDPOINT, userId)
                        .header("actor", "auto-transfer")
                        .bodyValue(command)
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .bodyToMono(DeactivationValue.class)
                        .onErrorMap(UserSecurityClientException::new)
                        .blockOptional()
                        .orElse(null)
                );
        } catch (Exception exception) {
            throw new DeactivationFailedException(exception.getMessage());
        }
    }
}
