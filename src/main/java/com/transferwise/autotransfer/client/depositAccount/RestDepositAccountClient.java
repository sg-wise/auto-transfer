package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.deposit.api.vo.DepositAccount;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;

@Slf4j
@Component
public class RestDepositAccountClient implements DepositAccountClient {
    private RestTemplate restTemplate;

    @Autowired
    public RestDepositAccountClient(@Qualifier("depositAccountRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
    public List<DepositAccount> getBalanceDepositAccounts(Long profileId) {
        try {
            ResponseEntity<List<DepositAccount>> response = restTemplate.exchange("/v2/accounts?profileId={id}&settlementType=BALANCE",
                    HttpMethod.GET, null,
                    new ParameterizedTypeReference<List<DepositAccount>>() {},
                    String.valueOf(profileId.longValue()));

            if (response.getStatusCode().equals(HttpStatus.NOT_FOUND)) {
                return Collections.emptyList();
            } else {
                return response.getBody();
            }
        } catch (Exception e) {
            log.info("Deposit Account call failed: {}", e.getMessage());
            throw new DepositAccountClientException(e);
        }
    }
}
