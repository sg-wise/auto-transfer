package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.deposit.api.vo.AccountSettlementType;
import com.transferwise.deposit.api.vo.DepositAccount;
import com.transferwise.fx.payment.SiteCurrency;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Arrays;

@Service
@Slf4j
public class RestDepositAccountClient implements DepositAccountClient {

    private final RestTemplate restTemplate;

    public RestDepositAccountClient(@Qualifier("depositAccountRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Override
    @Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
    public boolean hasActiveBalanceDetails(Long profileId, SiteCurrency currency) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder
                    .fromHttpUrl("/v2/accounts")
                    .queryParam("profileId", profileId)
                    .queryParam("currency", currency)
                    .queryParam("settlementType", AccountSettlementType.BALANCE.name());

            ResponseEntity<DepositAccount[]> response = restTemplate
                    .getForEntity(builder.build().toUri().toString(), DepositAccount[].class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                return false;
            }

            return Arrays.stream(response.getBody()).anyMatch(DepositAccount::getActive);

        } catch (Exception e) {
            log.info("Deposit Account Service call failed: {}", e.getMessage());
            throw new DepositAccountClientException(e);
        }
    }
}
