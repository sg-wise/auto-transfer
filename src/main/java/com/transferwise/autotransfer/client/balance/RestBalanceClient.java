package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.balance.api.vo.AccountTypeValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Component
@Slf4j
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
            return response.isEligible() && AccountTypeValue.RECEIVE_ONLY.equals(response.getAccountType());
        } catch (Exception e) {
            throw new BalanceClientException(e);
        }
    }

    @Override
    public List<AccountResponse> getAccountsByProfileId(Long profileId) {
        try {
            ResponseEntity<List<AccountResponse>> response = restTemplate.exchange(
                    "/v2/borderless-accounts?profileIds={profileIds}",
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<List<AccountResponse>>() {
                    },
                    profileId);

            return response.getBody();
        } catch (Exception e) {
            throw new BalanceClientException(e);
        }
    }
}
