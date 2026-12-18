package com.transferwise.autotransfer.client.payin;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.payin.client.PayinClientResponseException;
import com.transferwise.payin.client.PaymentDetailsQueryParams;
import com.transferwise.payin.interfaces.api.PayinApiError;
import com.transferwise.payin.interfaces.api.payment.PaymentState;
import com.transferwise.payin.interfaces.api.payment.TwEntityType;
import com.transferwise.payin.interfaces.api.payment.dto.PaymentDto;
import com.transferwise.payin.interfaces.api.payment.dto.SenderDto;
import com.transferwise.payin.interfaces.attempt.AttemptType;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptRequest;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.payin.interfaces.attempt.ResponseStatus;
import com.transferwise.payin.interfaces.balance.BalancePayinRequest;
import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestPayinServiceClient implements PayinServiceClient {

  private static final String MAKE_PAYMENT_ATTEMPT_URL = "/v1/transfers/{transferId}/attempts";
  /**
   * The payment states payin-service counts as completed ({@code PartnerPaymentState.COMPLETED_STATES}), which V3
   * cannot filter by itself.
   */
  private static final Set<String> COMPLETED_PAYMENT_STATES = Stream.of(PaymentState.AUTHORISED, PaymentState.CAPTURED,
          PaymentState.CHARGED_BACK, PaymentState.CHARGEBACK_REVERSED)
      .map(Enum::name)
      .collect(Collectors.toUnmodifiableSet());
  private static final String BALANCE_ACCOUNT_NOT_FOUND = "balance.account-not-found";
  private static final String BALANCE_INSUFFICIENT_FUNDS = "balance.account.insufficient-funds";
  private static final String BALANCE_PAYMENT_OPTION_UNAVAILABLE = "balance.payment.option-unavailable";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);

  @Qualifier("customPayinServiceWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;
  private final com.transferwise.payin.client.PayinServiceClient payinServiceClient;


  @Override
  @Retryable(value = {Exception.class})
  public Optional<PaymentAttemptResponse> makePayment(BalanceFundingRequest request) {
    var transferId = request.getTransferId();
    var req = new PaymentAttemptRequest();
    req.setType(AttemptType.BALANCE);

    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .endpointName("PayinService.makePayment")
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
    public void processBalancePayin(BalanceFundingRequest request) {
        if (StringUtils.isBlank(request.getPayinSessionId())) {
            throw new IllegalStateException("Missing payinSessionId for balance funding of transferId=" + request.getTransferId());
        }
        var payinRequest = BalancePayinRequest.builder()
            .payinSessionId(request.getPayinSessionId())
            .build();
        try {
            payinServiceClient.processInternalBalancePayin(request.getProfileId(), payinRequest).block();
        } catch (PayinClientResponseException e) {
            log.info("Balance payin failed for transferId={} payinSessionId={} status={}",
                request.getTransferId(), request.getPayinSessionId(), e.getStatusCode());
            throw toBalancePayinException(e);
        }
        log.info("Balance payin completed for transferId={} payinSessionId={}", request.getTransferId(), request.getPayinSessionId());
    }

    private RuntimeException toBalancePayinException(PayinClientResponseException e) {
        var errorCode = Optional.ofNullable(e.getError()).map(PayinApiError::getCode).orElse(null);
        if (e.getStatusCode() == HttpStatus.UNPROCESSABLE_CONTENT.value()
            || (e.getStatusCode() == HttpStatus.NOT_FOUND.value() && BALANCE_ACCOUNT_NOT_FOUND.equals(errorCode))) {
            return new PayinClientException(ResponseStatus.REJECTED.name(), legacyRejectionCode(errorCode));
        }
        // Keep conflicts (including an already funded session) as failures, like the transfer attempt API.
        return e.getCause() instanceof WebClientResponseException responseError ? responseError : e;
    }

    private String legacyRejectionCode(String errorCode) {
        if (BALANCE_INSUFFICIENT_FUNDS.equals(errorCode)) {
            return "balance.insufficient-funds";
        }
        if (BALANCE_PAYMENT_OPTION_UNAVAILABLE.equals(errorCode)) {
            return "balance.payment-option-unavailable";
        }
        return errorCode;
    }

    @Override
    @Retryable(value = {Exception.class})
    public Void processReservedBalancePayin(Long profileId, ReservedBalancePayinRequest request) {
        return payinServiceClient.processReservedBalancePayin(profileId, request).block();
    }

    /**
     * Takes the newest completed payment first, which is the order payin-service's V2 transfer payments endpoint
     * returned them in. An error response is unwrapped from the payin client library's own exception, so the
     * {@link PayinClientException} thrown carries the {@link WebClientResponseException} that
     * {@link PayinClientException#isRejected()} needs to tell a rejection from an outage.
     */
    @Override
    public Optional<String> getSenderName(Long transferId) {
        List<PaymentDto> payments;
        try {
            payments = payinServiceClient.getPaymentsByTwEntity(TwEntityType.TRANSFER, String.valueOf(transferId),
                    PaymentDetailsQueryParams.fromIncludeSenderDetails(true))
                .blockOptional()
                .orElse(List.of());
        } catch (com.transferwise.payin.client.PayinClientException e) {
            throw new PayinClientException(
                e.getCause() instanceof WebClientResponseException responseError ? responseError : e);
        }

        return payments.stream()
            .filter(payment -> COMPLETED_PAYMENT_STATES.contains(payment.getState()))
            .sorted(Comparator.comparing(PaymentDto::getTimeCreated, Comparator.nullsLast(Comparator.<Instant>reverseOrder())))
            .map(PaymentDto::getSenders)
            .filter(Objects::nonNull)
            .flatMap(List::stream)
            .filter(Objects::nonNull)
            .map(SenderDto::getSenderName)
            .filter(StringUtils::isNotEmpty)
            .findFirst();
    }
}
