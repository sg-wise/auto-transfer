package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.response.AccountResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.Optional;

@RequiredArgsConstructor
public class CachedRestBalanceClient implements BalanceClient {

	private final BalanceClient balanceClient;

	@Override
	@Cacheable("balance")
	public boolean isProfileReceiveOnlyEligible(Long profileId) {
		return balanceClient.isProfileReceiveOnlyEligible(profileId);
	}

	@Override
	@Cacheable("balance")
	public Optional<AccountResponse> getActiveAccount(Long profileId) {
		return balanceClient.getActiveAccount(profileId);
	}
}
