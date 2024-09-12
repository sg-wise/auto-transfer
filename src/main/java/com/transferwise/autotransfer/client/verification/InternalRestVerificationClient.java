package com.transferwise.autotransfer.client.verification;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.fx.verification.interfaces.model.CredentialStateResponse;
import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeCommand;
import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Service
@RequiredArgsConstructor
public class InternalRestVerificationClient implements InternalVerificationClient {
    @Qualifier("internalVerificationWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;

    private static final String UPDATE_TRANSFER_PURPOSE_PATH = "/api/v2/profile/{profileId}/requirements/transfer-purpose";
    private static final String GET_CREDENTIAL_STATE_PATH = "/api/v2/profiles/{profileId}/credentials/{credentialType}/state";

    @Override
    public Mono<SaveTransferPurposeResult> updateTransferPurpose(SaveTransferPurposeCommand command) {
        return serviceCallManager.createServiceCall()
            .timeout(Duration.ofSeconds(6))
            .asIdempotent(true)
            .endpointName("VerificationClient.getSourceOfFundsByRequest")
            .perTryTimeout(Duration.ofSeconds(2)).toContext()
            .execute(() -> webClient.post().uri(UPDATE_TRANSFER_PURPOSE_PATH, command.getTransfer().getProfileId())
                .accept(MediaType.APPLICATION_JSON)
                .bodyValue(command)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(SaveTransferPurposeResult.class));
    }

    @Override
    public Mono<CredentialStateResponse> getCredentialState(Long profileId, String credentialType) {
        return serviceCallManager.createServiceCall()
            .timeout(Duration.ofSeconds(6))
            .asIdempotent(true)
            .endpointName("VerificationClient.getCredentialState")
            .perTryTimeout(Duration.ofSeconds(2)).toContext()
            .execute(() -> webClient.get().uri(GET_CREDENTIAL_STATE_PATH, profileId, credentialType)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(CredentialStateResponse.class)
            );
    }
}
