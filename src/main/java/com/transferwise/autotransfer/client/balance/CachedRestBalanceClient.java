package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.command.CreateWithdrawalCommand;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.WithdrawalResponse;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RequiredArgsConstructor
public class CachedRestBalanceClient implements BalanceClient {

	private final BalanceClient balanceClient;

	@Override
	@Cacheable("balance-client-get-profile-eligibility")
	public boolean isProfileReceiveOnlyEligible(Long profileId) {
		return balanceClient.isProfileReceiveOnlyEligible(profileId);
	}

	@Override
	@Cacheable("balance-client-get-active-account")
	public Optional<AccountResponse> getActiveAccount(Long profileId) {
		return balanceClient.getActiveAccount(profileId);
	}

	@Override
	@Cacheable(value="profileBalances")
	public List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query) {
		return balanceClient.getProfileBalances(profileId, query);
	}

	@Override
	public WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand) {
		return balanceClient.createWithdrawal(profileId, idempotenceUUID, withdrawalCommand);
	}
}
