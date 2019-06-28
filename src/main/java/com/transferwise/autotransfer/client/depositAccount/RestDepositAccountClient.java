package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.deposit.api.vo.DepositAccount;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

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
            log.info("Reply: {}", restTemplate.getForObject("/v2/accounts?profileId={id}&settlementType=BALANCE", String.class,
                    String.valueOf(profileId.longValue())));

            DepositAccountList account = restTemplate.getForObject("/v2/accounts?profileId={id}&settlementType=BALANCE", DepositAccountList.class,
                    String.valueOf(profileId.longValue()));
            return account.getAccounts();

        } catch (Exception e) {
            log.info("Deposit Account call failed: {}", e.getMessage());
            throw new DepositAccountClientException(e);
        }
    }
}
