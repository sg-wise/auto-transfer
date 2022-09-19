package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.autotransfer.client.balance.BalanceClientException;
import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.deposit.api.vo.AccountSettlementType;
import com.transferwise.deposit.api.vo.DepositAccount;
import com.transferwise.fx.payment.SiteCurrency;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Service
@RequiredArgsConstructor
public class RestDepositAccountClient implements DepositAccountClient {

  private static final String GET_ACTIVE_BANK_DETAILS_FOR_PROFILE = "/v2/accounts";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("depositAccountWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  @Override
  public List<DepositAccount> getActiveBankDetailsForProfile(Long profileId,
      SiteCurrency currency) {
    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("DepositAccount.getActiveBankDetailsForProfile")
        .toContext()
        .execute(
            () -> webClient.get()
                .uri(uriBuilder ->
                    uriBuilder.path(GET_ACTIVE_BANK_DETAILS_FOR_PROFILE)
                        .queryParam("profileId", profileId)
                        .queryParam("currency", currency.getCode())
                        .queryParam("settlementType", AccountSettlementType.BALANCE.name())
                        .build(profileId)
                )
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(new ParameterizedTypeReference<List<DepositAccount>>() {
                })
                .onErrorMap(BalanceClientException::new)
                .blockOptional()
                .orElse(Collections.emptyList())
        );
  }

  @Override
  @Retryable(value = {
      Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
  public boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency) {
    return getActiveBankDetailsForProfile(profileId, currency)
        .stream()
        .anyMatch(DepositAccount::getActive);
  }
}
