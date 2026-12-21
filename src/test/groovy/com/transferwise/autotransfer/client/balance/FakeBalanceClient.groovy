package com.transferwise.autotransfer.client.balance

import com.transferwise.balance.presentation.api.models.BalancesResponse
import com.transferwise.balance.presentation.api.models.CreateBalancesRequest
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccount
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccountsResponse
import com.wise.balance.interfaces.command.CreateWithdrawalCommand
import com.wise.balance.interfaces.command.UpdateWithdrawalCommand
import com.wise.balance.interfaces.command.MovementCommand
import com.wise.balance.interfaces.command.OpenBalanceV4Command
import com.wise.balance.interfaces.command.UpdateAccountCommand
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.query.GetAvailableFundsQuery
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.response.AvailableFundsResponse
import com.wise.balance.interfaces.response.ConversionResponse
import com.wise.balance.interfaces.response.EligibilityResponse
import com.wise.balance.interfaces.response.WithdrawalResponse
import com.wise.balance.interfaces.vo.v4.BalanceValue
import reactor.core.publisher.Mono

import static java.util.Optional.empty

class FakeBalanceClient implements BalanceClient {

	@Override
	Mono<EligibilityResponse> getBorderlessEligibility(Long profileId) {
		return Mono.empty()
	}

	@Override
	boolean isProfileReceiveOnlyEligible(Long profileId) {
		return true
	}

	@Override
	Optional<AccountResponse> getActiveAccount(Long profileId) {
		return empty()
	}

	@Override
	Optional<AccountResponse> updateAccount(Long profileId, UpdateAccountCommand command) {
		return empty()
	}

	@Override
	List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query) {
		return List.of()
	}

    @Override
    AvailableFundsResponse getAvailableFunds(Long profileId, GetAvailableFundsQuery query) {
        return null
    }

    @Override
	WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand) {
		return null
	}

    @Override
    WithdrawalResponse getBalanceReservation(Long transactionId) {
        return null
    }

    @Override
    WithdrawalResponse updateWithdrawal(Long profileId, Long withdrawalId, UpdateWithdrawalCommand withdrawalCommand) {
        return null
    }

    @Override
    Optional<BalanceValue> getBalance(Long profileId, Long balanceId) {
        return null
    }

    @Override
    Optional<MultiCurrencyAccount> getMultiCurrencyAccountById(Long profileId, Long accountId) {
        return null
    }

    @Override
    ConversionResponse moneyMovementForProfile(Long profileId, UUID idempotenceUUID, MovementCommand movementCommand) {
        return null
    }

    @Override
    Optional<MultiCurrencyAccountsResponse> getMultiCurrencyAccounts(Long profileId) {
        return Optional.empty()
    }

    @Override
    BalanceValue openBalance(Long profileId, OpenBalanceV4Command command, UUID idempotencyId) {
        return null
    }

    @Override
    AccountResponse accountByProfileId(Long profileId) {
        return null
    }
}
