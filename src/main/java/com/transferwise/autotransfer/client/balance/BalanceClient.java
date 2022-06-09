package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.api.command.CreateWithdrawalCommand;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.response.WithdrawalResponse;

import java.util.Optional;
import java.util.UUID;

public interface BalanceClient {
	boolean isProfileReceiveOnlyEligible(Long profileId);
	Optional<AccountResponse> getActiveAccount(Long profileId);
	WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand);
}
