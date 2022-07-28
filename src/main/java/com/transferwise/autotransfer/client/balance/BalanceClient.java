package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.command.CreateWithdrawalCommand;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.WithdrawalResponse;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.v4.BalanceValue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BalanceClient {
	boolean isProfileReceiveOnlyEligible(Long profileId);
	Optional<AccountResponse> getActiveAccount(Long profileId);
	List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query);
	WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand);
}
