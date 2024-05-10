package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.ninjas.interfaces.TagDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestNinjasClient implements NinjasClient {

    private static final String GET_USER_TAGS_URL = "/v1/account/{userId}/tags";
    private static final String ADD_TRANSFER_TAG_URL = "/v1/transfer/{transferId}/tags";
    private static final String ADD_BANK_TRANSACTION_TAG_URL = "/v1/bank_transaction/{bankTransactionId}/tags";
    private static final String GET_SENDER_NAME_URL = "/v1/transfers/{transferId}/sender-name";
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

    @Override
    public Optional<String> getSenderName(Long transferId) {
        return serviceCallManager.createServiceCall()
            .timeout(Duration.ofMillis(1500))
            .asIdempotent(true)
            .endpointName("Ninjas.getSenderName")
            .perTryTimeout(Duration.ofMillis(500))
            .toContext()
            .execute(() -> webClient.get()
                .uri(GET_SENDER_NAME_URL, transferId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(NinjasClient.SenderNameResponse.class)
                .onErrorMap(NinjasClientException::new)
                .blockOptional()
                .map(SenderNameResponse::getSenderName)
            );
    }

    @Override
    public Optional<AddTransferTagResponse> addTransferTag(Long transferId, String tag) {
        var requestBody = AddTransferTagRequest.builder().name(tag).build();
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("Ninjas.addTransferTag")
            .toContext()
            .execute(
                () -> webClient.post().uri(ADD_TRANSFER_TAG_URL, transferId)
                    .bodyValue(requestBody)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, clientResponse -> Mono.empty())
                    .bodyToMono(AddTransferTagResponse.class)
                    .onErrorMap(NinjasClientException::new)
                    .blockOptional()
            );
    }

    @Override
    public Optional<AddBankTransactionTagResponse> addBankTransactionTag(Long bankTransactionId, String tag) {
        var requestBody = AddBankTransactionTagRequest.builder().name(tag).build();
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("Ninjas.addBankTransactionTag")
            .toContext()
            .execute(
                () -> webClient.post().uri(ADD_BANK_TRANSACTION_TAG_URL, bankTransactionId)
                    .bodyValue(requestBody)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, clientResponse -> Mono.empty())
                    .bodyToMono(AddBankTransactionTagResponse.class)
                    .onErrorMap(NinjasClientException::new)
                    .blockOptional()
            );
    }
}
