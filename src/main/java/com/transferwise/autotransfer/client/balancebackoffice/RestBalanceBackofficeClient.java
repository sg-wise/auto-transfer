package com.transferwise.autotransfer.client.balancebackoffice;

import com.fasterxml.jackson.databind.JsonNode;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.servicecomms.ServiceCallManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

@Component
@Qualifier("non-cached")
@RequiredArgsConstructor
@Slf4j
public class RestBalanceBackofficeClient implements BalanceBackofficeClient {

    private static final String IDEMPOTENCE_UUID_HEADER_FIELD = "X-idempotence-uuid";
    private static final String CREATE_BALANCE_RESERVATION_ENDPOINT = "/v1/profiles/{profileId}/reservations";
    private static final String RELEASE_BALANCE_RESERVATION_ENDPOINT = "/v1/profiles/{profileId}/reservations/{balanceTransactionId}";

    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Qualifier("balanceBackofficeWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;

    @Override
    public ReservationResponse createReservation(Long profileId,
                                                 ReservationRequest reservationRequest, UUID idempotenceUUID) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .endpointName("createReservation")
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .toContext()
            .execute(
                () -> webClient.post().uri(CREATE_BALANCE_RESERVATION_ENDPOINT, profileId)
                    .bodyValue(reservationRequest)
                    .headers(headers -> {
                        if (idempotenceUUID != null) {
                            headers.set(IDEMPOTENCE_UUID_HEADER_FIELD, idempotenceUUID.toString());
                        }
                    })
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(ReservationResponse.class)
                    .onErrorMap(BalanceBackofficeClientException::new)
                    .blockOptional()
                    .orElse(null)
            );
    }

    @Override
    public ReservationReleaseStatus releaseReservation(Long profileId, Long balanceReservationId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .endpointName("releaseReservation")
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .toContext()
            .execute(
                () -> webClient.delete().uri(RELEASE_BALANCE_RESERVATION_ENDPOINT, profileId, balanceReservationId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(Void.class)
                    .thenReturn(ReservationReleaseStatus.RELEASED)
                    .onErrorResume(WebClientResponseException.class, error -> {
                        if (isCompletedWithdrawal(error, balanceReservationId)) {
                            log.info("Reservation {} for profile {} is already completed", balanceReservationId, profileId);
                            return Mono.just(ReservationReleaseStatus.COMPLETED);
                        }
                        return Mono.error(error);
                    })
                    .block()
            );
    }

    private boolean isCompletedWithdrawal(WebClientResponseException error, Long balanceReservationId) {
        if (error.getStatusCode().value() != HttpStatus.UNPROCESSABLE_CONTENT.value()) {
            return false;
        }
        try {
            // Balance returns: {"code":"wrong.transaction.state","message":"Cannot cancel withdrawal 123 in COMPLETED state"}
            JsonNode body = DefaultJsonConverter.instance().toObject(error.getResponseBodyAsString(), JsonNode.class);
            return body != null && "wrong.transaction.state".equals(body.path("code").asText())
                && ("Cannot cancel withdrawal " + balanceReservationId + " in COMPLETED state").equals(body.path("message").asText());
        } catch (Exception e) {
            return false;
        }
    }
}
