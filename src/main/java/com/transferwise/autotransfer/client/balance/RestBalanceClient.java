package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.command.CreateWithdrawalCommand;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.balance.api.response.WithdrawalResponse;
import com.transferwise.balance.api.vo.AccountTypeValue;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static java.util.Optional.empty;
import static java.util.Optional.ofNullable;

@Component
@Qualifier("non-cached")
public class RestBalanceClient implements BalanceClient {

    protected RestTemplate restTemplate;

    private static final String IDEMPOTENCE_UUID_HEADER_FIELD = "X-idempotence-uuid";
    private static final String GET_PROFILE_BORDERLESS_ELIGIBILITY_ENDPOINT = "/v2/borderless-accounts/eligibility?profileId={profileId}";
    private static final String GET_ACTIVE_ACCOUNT_FOR_PROFILE_ENDPOINT = "/v2/profiles/{profileId}/account";
    private static final String CREATE_BALANCE_WITHDRAWAL_ENDPOINT = "/v2/profiles/{profileId}/account/withdrawals";
    private static final String GET_BALANCES_FOR_PROFILE_ENDPOINT = "/v4/internal/profiles/{profileId}/balances?types={types}&includeHidden={includeHidden}";

    @Autowired
    public RestBalanceClient(@Qualifier("balanceRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Retryable(value = {Exception.class})
    public boolean isProfileReceiveOnlyEligible(Long profileId) {
        try {
            EligibilityResponse response = restTemplate.getForObject(GET_PROFILE_BORDERLESS_ELIGIBILITY_ENDPOINT, EligibilityResponse.class, profileId);
            return response.isEligible() && AccountTypeValue.RECEIVE_ONLY.name().equals(response.getAccountType());
        } catch (Exception e) {
            throw new BalanceClientException(e);
        }
    }

    @Retryable(value = {Exception.class})
    public Optional<AccountResponse> getActiveAccount(Long profileId) {
        try {
            ResponseEntity<AccountResponse> response = restTemplate.getForEntity(GET_ACTIVE_ACCOUNT_FOR_PROFILE_ENDPOINT, AccountResponse.class, profileId);
            if (response.getStatusCode().equals(HttpStatus.NOT_FOUND)) {
                return empty();
            } else {
                return ofNullable(response.getBody()).filter(AccountResponse::isActive);
            }
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().equals(HttpStatus.NOT_FOUND)) {
                return empty();
            }
            throw new BalanceClientException(e);
        } catch (Exception e) {
            throw new BalanceClientException(e);
        }
    }

    @Override
    public List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query) {
        try {
            ResponseEntity<BalanceValue[]> response = restTemplate.getForEntity(GET_BALANCES_FOR_PROFILE_ENDPOINT,
                    BalanceValue[].class, profileId,
                    query.getTypes().stream().map(BalanceTypeValue::name).collect(Collectors.joining(",")),
                    query.isIncludeHidden()
            );
            if (response.getStatusCode().equals(HttpStatus.NOT_FOUND) || response.getBody() == null) {
                return List.of();
            } else {
                return List.of(response.getBody());
            }
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().equals(HttpStatus.NOT_FOUND)) {
                return List.of();
            }
            throw new BalanceClientException(e);
        } catch (Exception e) {
            throw new BalanceClientException(e);
        }
    }

    @Override
    public WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand) {
        try {
            var headers = new HttpHeaders();
            if (idempotenceUUID != null) {
                headers.add(IDEMPOTENCE_UUID_HEADER_FIELD, idempotenceUUID.toString());
            }

            return restTemplate.postForEntity(CREATE_BALANCE_WITHDRAWAL_ENDPOINT, new HttpEntity<>(withdrawalCommand, headers), WithdrawalResponse.class, profileId).getBody();
        } catch (Exception ex) {
            throw new BalanceClientException(ex);
        }
    }
}
