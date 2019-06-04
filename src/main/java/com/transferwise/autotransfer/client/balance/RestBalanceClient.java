package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.EligibilityResponse;
import com.transferwise.balance.api.vo.AccountTypeValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

import static java.util.Optional.ofNullable;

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

    @Retryable(value = {Exception.class})
    public Optional<AccountResponse> getActiveAccount(Long profileId) {
        try {
            return ofNullable(restTemplate.getForObject("/v2/profiles/{profileId}/account", AccountResponse.class, profileId))
                    .filter(AccountResponse::isActive);
        } catch (Exception e) {
            log.error("[DEPO NO ORDER] Exception during balance call", e);
            throw new BalanceClientException(e);
        }
    }


}
