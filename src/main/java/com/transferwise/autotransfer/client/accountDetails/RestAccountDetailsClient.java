package com.transferwise.autotransfer.client.accountDetails;

import com.transferwise.account.interfaces.v2.Account;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@Slf4j
public class RestAccountDetailsClient implements AccountDetailsClient {

    private static final String CREATE_ACCOUNT_URL = "/v2/accounts";
    private static final String GET_ACCOUNT_URL = "/v2/accounts/{id}";

    private final RestTemplate restTemplate;

    public RestAccountDetailsClient(@Qualifier("accountDetailsRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Override
    public Account createAccount(Account account) {
        log.info("Creating {} refund account for profile {}", account.getType(), account.getProfileId());
        String createAccountUrl = UriComponentsBuilder.fromPath(CREATE_ACCOUNT_URL).toUriString();
        return restTemplate.postForObject(createAccountUrl, account, Account.class);
    }

    @Override
    public Account getAccount(long accountId) {
        log.info("Getting account with ID {}", accountId);
        return restTemplate.getForObject(GET_ACCOUNT_URL, Account.class, accountId);
    }
}