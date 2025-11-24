package com.transferwise.autotransfer.client.depositaccount;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.deposit.api.query.GetAccountsQuery;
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

    private static final String GET_ACCOUNTS_FOR_QUERY = "/v3/accounts/query";
    private static final String REACTIVATE_ACCOUNT_DETAILS = "/v3/profiles/{profileId}/accounts/{accountId}/activate";
    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Qualifier("depositAccountWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;

    @Override
    public List<DepositAccount> getAccounts(long profileId) {
        var query = GetAccountsQuery.builder()
            .profileId(profileId)
            .build();
        return getAccountsForQuery(query);
    }

    @Override
    @Retryable(value = {
        Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
    public boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency) {
        return !getActiveDepositAccounts(profileId, currency, AccountSettlementType.BALANCE).isEmpty();
    }

    @Override
    public List<DepositAccount> getActiveDepositAccounts(Long profileId, SiteCurrency currency, AccountSettlementType settlementType) {
        var query = GetAccountsQuery.builder()
            .profileId(profileId)
            .currency(currency)
            .settlementType(settlementType)
            .build();

        return getAccountsForQuery(query)
            .stream()
            .filter(DepositAccount::getActive)
            .toList();
    }

    @Override
    public void activateAccount(Long profileId, Long accountId) {
        serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("DepositAccount.activateAccount")
            .toContext()
            .execute(
                () -> webClient.put().uri(REACTIVATE_ACCOUNT_DETAILS, profileId, accountId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(Void.class)
                    .block()
            );
    }

    private List<DepositAccount> getAccountsForQuery(GetAccountsQuery query) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("DepositAccount.getAccounts")
            .toContext()
            .execute(
                () -> webClient.post()
                    .uri(GET_ACCOUNTS_FOR_QUERY)
                    )
                    .bodyValue(query)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(new ParameterizedTypeReference<List<DepositAccount>>() {
                    })
                    .onErrorMap(DepositAccountClientException::new)
                    .blockOptional()
                    .orElse(Collections.emptyList());
    }
}
