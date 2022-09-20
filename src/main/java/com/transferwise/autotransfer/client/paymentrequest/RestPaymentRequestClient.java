package com.transferwise.autotransfer.client.paymentrequest;

import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
@Qualifier("non-cached")
@RequiredArgsConstructor
public class RestPaymentRequestClient implements PaymentRequestClient {

  @Qualifier("paymentRequestWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  private static final String FETCH_PAYMENT_REQUESTS = "/v1/acquiring/payment-requests";
  private static final String FETCH_PAYER = "/v1/acquiring/payers/{payerId}";

  private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(4);
  private static final Duration DEFAULT_RETRY_TIMEOUT = Duration.ofSeconds(2);

  @Override
  public Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequests(String linkedPaymentType, String linkedPaymentId) {
    return serviceCallManager.createServiceCall()
        .timeout(DEFAULT_REQUEST_TIMEOUT)
        .asIdempotent(true)
        .endpointName("PaymentRequestClient.fetchLinkedPaymentRequests")
        .perTryTimeout(DEFAULT_RETRY_TIMEOUT)
        .toContext()
        .execute(
            () -> webClient.get()
                .uri(FETCH_PAYMENT_REQUESTS, uriBuilder ->
                    uriBuilder
                    .queryParam("linkedPaymentType", linkedPaymentType)
                    .queryParam("linkedPaymentId", linkedPaymentId)
                    .build())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(PaginatedPaymentRequestList.class)
                .blockOptional()
        );
  }

  @Override
  public Optional<PayerValue> fetchPayer(String payerId) {
    return serviceCallManager.createServiceCall()
        .timeout(DEFAULT_REQUEST_TIMEOUT)
        .asIdempotent(true)
        .endpointName("fetchPayer")
        .perTryTimeout(DEFAULT_RETRY_TIMEOUT)
        .toContext()
        .execute(
            () -> webClient.get()
                .uri(FETCH_PAYER, payerId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(PayerValue.class)
                .blockOptional()
        );
  }
}
