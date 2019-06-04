package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.AccountResponse;

import java.util.Optional;

public interface BalanceClient {
	boolean isProfileReceiveOnlyEligible(Long profileId);
	Optional<AccountResponse> getActiveAccount(Long profileId);
	Optional<AccountResponse> getAccount(Long profileId);
}
