package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.AccountResponse;

import java.util.List;

public interface BalanceClient {
	boolean isProfileReceiveOnlyEligible(Long profileId);
	List<AccountResponse> getAccountsByProfileId(Long profileId);
}
