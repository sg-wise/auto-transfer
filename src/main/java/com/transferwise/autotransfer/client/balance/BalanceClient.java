package com.transferwise.autotransfer.client.balance;

import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.response.AccountResponse;
import com.wise.balance.interfaces.response.EligibilityResponse;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.v4.BalanceValue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface BalanceClient {

	public Mono<EligibilityResponse> getBorderlessEligibility(Long profileId);

	boolean isProfileReceiveOnlyEligible(Long profileId);

	Optional<AccountResponse> getActiveAccount(Long profileId);

	List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query);

	WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand);
}
