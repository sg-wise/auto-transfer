package com.transferwise.autotransfer.client.balance

import com.transferwise.balance.api.command.CreateWithdrawalCommand
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.response.WithdrawalResponse
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.v4.BalanceValue

import static java.util.Optional.empty

class FakeBalanceClient implements BalanceClient {

	@Override
	boolean isProfileReceiveOnlyEligible(Long profileId) {
		return true;
	}

	@Override
	Optional<AccountResponse> getActiveAccount(Long profileId) {
		return empty();
	}

	@Override
	List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query) {
		return List.of();
	}

	@Override
	WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand) {
		return null;
	}
}
