package com.transferwise.autotransfer.client.accountDetails;

import com.transferwise.account.interfaces.ErrorResponse;
import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.common.servicecomms.ServiceCallManager;
import java.time.Duration;
import java.util.Optional;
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
public class RestAccountDetailsClient implements AccountDetailsClient {

  private static final String CREATE_ACCOUNT_URL = "/v2/accounts";
  private static final String GET_ACCOUNT_URL = "/v2/accounts/{id}";
  private static final String GET_DEFAULT_ACCOUNT = "/v2/default-accounts/accounts?userId={userId}&currency={currency}";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("accountDetailsWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  @Override
  public Account createAccount(Account account) {
    log.info("Creating {} recipient for profile {}", account.getType(), account.getProfileId());
    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .endpointName("accountDetailsCreate")
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(false)
        .toContext()
        .execute(
            () -> webClient.post().uri(CREATE_ACCOUNT_URL)
                .bodyValue(account)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.UNPROCESSABLE_ENTITY::equals,
                    clientResponse -> clientResponse.bodyToMono(ErrorResponse.class)
                        .map(ErrorResponse::getErrors)
                        .map(list -> new IllegalArgumentException(list.get(0).getCode())))
                .bodyToMono(Account.class)
                .blockOptional()
                .orElse(null)
        );
  }

  @Override
  public Account getAccount(long accountId) {
    log.info("Getting account with ID {}", accountId);

    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .perTryTimeout(PER_TRY_TIMEOUT)
        .asIdempotent(true)
        .endpointName("accountDetailsFindById")
        .toContext()
        .execute(
            () -> webClient.get().uri(GET_ACCOUNT_URL, accountId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(Account.class)
                .blockOptional()
                .orElse(null)
        );
  }

  @Override
  public Optional<Account> getDefaultAccount(DefaultAccountRequest request) {
    return serviceCallManager.createServiceCall()
        .timeout(Duration.ofSeconds(6))
        .endpointName("accountDetailsGetDefault")
        .perTryTimeout(Duration.ofSeconds(2))
        .toContext()
        .execute(
            () -> webClient.get().uri(GET_DEFAULT_ACCOUNT, request.getUserId(),
                    request.getCurrency().getAlpha3Code())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                .bodyToMono(Account.class)
                .blockOptional()
        );
  }
}