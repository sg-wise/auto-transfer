package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.presentation.api.models.*;
import com.transferwise.common.servicecomms.ServiceCallManager;
import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.command.MovementCommand;
import com.wise.balance.interfaces.command.OpenBalanceV4Command;
import com.wise.balance.interfaces.command.UpdateAccountCommand;
import com.wise.balance.interfaces.command.UpdateWithdrawalCommand;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.query.GetAvailableFundsQuery;
import com.wise.balance.interfaces.response.*;
import com.wise.balance.interfaces.vo.AccountTypeValue;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.OwnershipValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

@Component
@Qualifier("non-cached")
@RequiredArgsConstructor
public class RestBalanceClient implements BalanceClient {
    private static final String IDEMPOTENCE_UUID_HEADER_FIELD = "X-idempotence-uuid";
    private static final String GET_PROFILE_BORDERLESS_ELIGIBILITY_ENDPOINT = "/v2/borderless-accounts/eligibility?profileId={profileId}";
    private static final String ACCOUNT_FOR_PROFILE_ENDPOINT = "/v2/profiles/{profileId}/account";
    private static final String CREATE_BALANCE_WITHDRAWAL_ENDPOINT = "/v2/profiles/{profileId}/account/withdrawals";
    private static final String GET_BALANCES_FOR_PROFILE_ENDPOINT = "/v4/internal/profiles/{profileId}/balances";
    private static final String GET_AVAILABLE_FUNDS_FOR_PROFILE_ENDPOINT = "/v2/profiles/{profileId}/account/available-funds";

    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Qualifier("balanceWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;
    private final com.wise.balance.client.BalanceClient balanceClient;


    @Retryable(value = {Exception.class})
    public Mono<EligibilityResponse> getBorderlessEligibility(Long profileId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("getBorderlessEligibilityForProfile")
            .toContext()
            .execute(
                () -> webClient.get().uri(GET_PROFILE_BORDERLESS_ELIGIBILITY_ENDPOINT, profileId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(EligibilityResponse.class)
                    .onErrorMap(BalanceClientException::new)
            );
    }

    public boolean isProfileReceiveOnlyEligible(Long profileId) {
        return getBorderlessEligibility(profileId)
            .blockOptional()
            .filter(EligibilityResponse::isEligible)
            .filter(response -> AccountTypeValue.RECEIVE_ONLY.name().equals(response.getAccountType()))
            .isPresent();
    }

    @Retryable(value = {Exception.class})
    public Optional<AccountResponse> getActiveAccount(Long profileId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("getActiveBorderlessAccount")
            .toContext()
            .execute(
                () -> webClient.get().uri(ACCOUNT_FOR_PROFILE_ENDPOINT, profileId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(AccountResponse.class)
                    .onErrorMap(BalanceClientException::new)
                    .blockOptional()
            );
    }

    @Override
    public Optional<AccountResponse> updateAccount(Long profileId, UpdateAccountCommand command) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("updateAccount")
            .toContext()
            .execute(
                () -> webClient.put().uri(ACCOUNT_FOR_PROFILE_ENDPOINT, profileId)
                    .bodyValue(command)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(AccountResponse.class)
                    .onErrorMap(BalanceClientException::new)
                    .blockOptional()
            );
    }

    @Override
    public List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("getProfileBalances")
            .toContext()
            .execute(
                () -> webClient.get()
                    .uri(GET_BALANCES_FOR_PROFILE_ENDPOINT, uriBuilder ->
                        uriBuilder
                            .queryParam("types", query.getTypes().stream().map(BalanceTypeValue::name).collect(Collectors.joining(",")))
                            .queryParam("includeHidden", query.isIncludeHidden())
                            .build(profileId)
                    )
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
                    .bodyToMono(new ParameterizedTypeReference<List<BalanceValue>>() {
                    })
                    .onErrorMap(BalanceClientException::new)
                    .blockOptional()
                    .orElse(Collections.emptyList())
            );
    }

    @Override
    public AvailableFundsResponse getAvailableFunds(Long profileId, GetAvailableFundsQuery query) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .perTryTimeout(PER_TRY_TIMEOUT)
            .asIdempotent(true)
            .endpointName("getAvailableFunds")
            .toContext()
            .execute(
                () -> webClient.get()
                    .uri(GET_AVAILABLE_FUNDS_FOR_PROFILE_ENDPOINT, uriBuilder ->
                        uriBuilder
                            .queryParam("currency", query.getCurrency().getAlpha3Code())
                            .queryParam("investmentStates", query.getInvestmentStates().stream().map(InvestmentStateValue::name).collect(Collectors.joining(",")))
                            .queryParam("allowOtherCurrencies", query.getAllowOtherCurrencies())
                            .queryParam("ignoreConversionFees", query.getIgnoreConversionFees())
                            .queryParam("balanceTypes", query.getBalanceTypes().stream().map(BalanceTypeValue::name).collect(Collectors.joining(",")))
                            .queryParam("ownerships", query.getOwnerships().stream().map(OwnershipValue::name).collect(Collectors.joining(",")))
                            .build(profileId)
                    )
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(AvailableFundsResponse.class)
                    .onErrorResume(t -> t instanceof WebClientResponseException.NotFound, t -> Mono.empty())
                    .blockOptional()
                    .orElse(null)
            );
    }

    @Override
    public WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .endpointName("createWithdrawal")
            .asIdempotent(false)
            .toContext()
            .execute(
                () -> webClient.post().uri(CREATE_BALANCE_WITHDRAWAL_ENDPOINT, profileId)
                    .bodyValue(withdrawalCommand)
                    .headers(headers -> {
                        if (idempotenceUUID != null) {
                            headers.set(IDEMPOTENCE_UUID_HEADER_FIELD, idempotenceUUID.toString());
                        }
                    })
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(WithdrawalResponse.class)
                    .onErrorMap(BalanceClientException::new)
                    .blockOptional()
                    .orElse(null)
            );
    }

    @Override
    public WithdrawalResponse getBalanceReservation(Long balanceReservationId) {
        return (WithdrawalResponse) balanceClient.getTransactionById(balanceReservationId).block();
    }

    @Override
    public WithdrawalResponse updateWithdrawal(Long profileId, Long withdrawalId, UpdateWithdrawalCommand withdrawalCommand) {
        return balanceClient.updateWithdrawal(profileId, withdrawalId, withdrawalCommand).block();
    }

    @Override
    public Optional<BalanceValue> getBalance(Long profileId, Long balanceId) {
        return balanceClient.getBalanceById(profileId, balanceId).blockOptional();
    }

    @Override
    public Optional<MultiCurrencyAccount> getMultiCurrencyAccountById(Long profileId, Long accountId) {
        return balanceClient.getMultiCurrencyAccountById(profileId, accountId).blockOptional();
    }

    @Override
    public ConversionResponse moneyMovementForProfile(Long profileId, UUID idempotenceUUID, MovementCommand movementCommand) {
        return balanceClient.createMovement(profileId, idempotenceUUID, movementCommand).block();
    }

    @Override
    public Optional<MultiCurrencyAccountsResponse> getMultiCurrencyAccounts(Long profileId) {
        return balanceClient.getMultiCurrencyAccounts(profileId)
            .onErrorResume(t -> t instanceof WebClientResponseException.NotFound, t -> Mono.empty())
            .blockOptional();
    }

    @Override
    public BalanceValue openBalance(Long profileId, OpenBalanceV4Command command, UUID idempotencyId) {
        return balanceClient.openBalance(profileId, command, idempotencyId).block();
    }

    @Override
    public AccountResponse accountByProfileId(Long profileId) {
        return balanceClient.accountByProfileId(profileId).block();
    }
}
