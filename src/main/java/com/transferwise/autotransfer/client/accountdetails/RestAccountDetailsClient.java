package com.transferwise.autotransfer.client.accountdetails;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.default_account.DefaultAccountParams;
import com.transferwise.account.interfaces.v2.parameters.EmptyAccount;
import com.transferwise.account.interfaces.v2.parameters.create.CreateAccountRequestConfiguration;
import com.transferwise.accountdetails.client.v2.AccountDetailsClientV2;
import javax.annotation.Nullable;

import java.util.Optional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RestAccountDetailsClient implements AccountDetailsClient {
    private final AccountDetailsClientV2 accountDetailsClient;

    @Override
    public Account createAccount(Account account) {
        return createAccount(account, null);
    }

    @Override
    public Account createAccount(Account account, @Nullable CreateAccountRequestConfiguration config) {
        log.info("Creating {} recipient for profile {}", account.getType(), account.getProfileId());
        return accountDetailsClient.createAccount(account, config).block();
    }

    @Override
    public Account createEmptyAccount(EmptyAccount account) {
        log.info("Creating empty recipient for profile {}", account.getProfileId());
        return accountDetailsClient.createEmptyAccount(account).block();
    }

    @Override
    public Account getAccount(long accountId) {
        log.info("Getting account with ID {}", accountId);
        return accountDetailsClient.fetchByIdForInternalUse(accountId, null).block();
    }

    @Override
    public Optional<Account> getDefaultAccount(DefaultAccountParams request) {
        return accountDetailsClient.fetchByDefaultAccount(request, null).blockOptional();
    }
}
