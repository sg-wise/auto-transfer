package com.transferwise.autotransfer.client.asiagateway;

import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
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
public class RestAsiaGatewayClient implements AsiaGatewayClient {

    private static final String GET_ACCOUNT_URL = "/v1/profiles/{profileId}/excess-money-account";
    private static final String DELETE_ACCOUNT_URL = "/v1/profiles/{profileId}/excess-money-account";
    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Qualifier("asiaGatewayWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;

    // Returns the excess money account when it exists. Returns null otherwise.
    public ExcessMoneyAccountModel getExcessMoneyAccount(Long profileId) {
        log.info("Getting excess money account for profile {}", profileId);
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("getExcessMoneyAccount")
            .toContext()
            .execute(
                () -> webClient.get().uri(GET_ACCOUNT_URL, profileId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(ExcessMoneyAccountModel.class)
                    .onErrorMap(AsiaGatewayClientException::new)
                    .blockOptional()
                    .orElse(null)
            );
    }

    public void deleteExcessMoneyAccount(Long profileId) {
        log.info("Deleting excess money account for profile {}", profileId);
        serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("deleteExcessMoneyAccount")
            .toContext()
            .execute(
                () -> webClient.delete().uri(DELETE_ACCOUNT_URL, profileId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(Void.class)
                    .block()
            );
    }
}
