package com.transferwise.autotransfer.client.payin;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.payin.interfaces.attempt.AttemptType;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptRequest;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestPayinServiceClient implements PayinServiceClient {

  private static final String MAKE_PAYMENT_ATTEMPT_URL = "/v1/transfers/{transferId}/attempts";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("customPayinServiceWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;
  private final com.transferwise.payin.client.PayinServiceClient payinServiceClient;


    @Override
  @Retryable(value = {Exception.class})
  public Optional<PaymentAttemptResponse> makePayment(Long transferId) {
    var req = new PaymentAttemptRequest();
    req.setType(AttemptType.BALANCE);

    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .endpointName("PayinService.makePayment")
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(false)
        .toContext()
        .execute(
            () -> webClient.post().uri(MAKE_PAYMENT_ATTEMPT_URL, transferId)
                .bodyValue(req)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.UNPROCESSABLE_CONTENT::equals,
                    clientResponse -> clientResponse.bodyToMono(PaymentAttemptResponse.class)
                        .map(t -> new PayinClientException(Optional.ofNullable(t.getStatus()).map(Enum::name)
                            .orElse(null), t.getErrorCode())))
                .bodyToMono(PaymentAttemptResponse.class)
                .blockOptional()
        );
  }

    @Override
    @Retryable(value = {Exception.class})
    public Void processReservedBalancePayin(Long profileId, ReservedBalancePayinRequest request) {
        return payinServiceClient.processReservedBalancePayin(profileId, request).block();
    }
}
