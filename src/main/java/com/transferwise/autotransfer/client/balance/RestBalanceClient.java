package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.balance.api.vo.AccountTypeValue;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

import static java.util.Optional.empty;
import static java.util.Optional.ofNullable;

@Component
@Qualifier("non-cached")
public class RestBalanceClient implements BalanceClient {
    protected RestTemplate restTemplate;

    @Autowired
    public RestBalanceClient(@Qualifier("balanceRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Retryable(value = {Exception.class})
    public boolean isProfileReceiveOnlyEligible(Long profileId) {
        try {
            EligibilityResponse response = restTemplate.getForObject("/v2/borderless-accounts/eligibility?profileId={profileId}",
                    EligibilityResponse.class,
                    profileId);
            return response.isEligible() && AccountTypeValue.RECEIVE_ONLY.name().equals(response.getAccountType());
        } catch (Exception e) {
            throw new BalanceClientException(e);
        }
    }

    @Retryable(value = {Exception.class})
    public Optional<AccountResponse> getActiveAccount(Long profileId) {
        try {
            ResponseEntity<AccountResponse> response = restTemplate.getForEntity("/v2/profiles/{profileId}/account", AccountResponse.class, profileId);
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

}
