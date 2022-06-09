package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.command.CreateWithdrawalCommand;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.WithdrawalResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.Optional;
import java.util.UUID;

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

	@Override
	public WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand) {
		return balanceClient.createWithdrawal(profileId, idempotenceUUID, withdrawalCommand);
	}
}
