package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.presentation.api.models.MultiCurrencyAccount;
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccountsResponse;
import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.command.MovementCommand;
import com.wise.balance.interfaces.command.OpenBalanceV4Command;
import com.wise.balance.interfaces.command.UpdateAccountCommand;
import com.wise.balance.interfaces.command.UpdateWithdrawalCommand;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.query.GetAvailableFundsQuery;
import com.wise.balance.interfaces.response.*;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import reactor.core.publisher.Mono;

@RequiredArgsConstructor
public class CachedRestBalanceClient implements BalanceClient {

    private final BalanceClient balanceClient;

    @Override
    @Cacheable("balance-client-get-profile-eligibility")
    public Mono<EligibilityResponse> getBorderlessEligibility(Long profileId) {
        return balanceClient.getBorderlessEligibility(profileId);
    }

    @Override
    @Cacheable("balance-client-is-profile-receive-only")
    public boolean isProfileReceiveOnlyEligible(Long profileId) {
        return balanceClient.isProfileReceiveOnlyEligible(profileId);
    }

    @Override
    @Cacheable("balance-client-get-active-account")
    public Optional<AccountResponse> getActiveAccount(Long profileId) {
        return balanceClient.getActiveAccount(profileId);
    }

    @Override
    public Optional<AccountResponse> updateAccount(Long profileId, UpdateAccountCommand command) {
        return balanceClient.updateAccount(profileId, command);
    }

    @Override
    @Cacheable(value = "profileBalances")
    public List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query) {
        return balanceClient.getProfileBalances(profileId, query);
    }

    @Override
    @Cacheable(value = "availableFunds")
    public AvailableFundsResponse getAvailableFunds(Long profileId, GetAvailableFundsQuery query) {
        return balanceClient.getAvailableFunds(profileId, query);
    }

    @Override
    public WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand) {
        return balanceClient.createWithdrawal(profileId, idempotenceUUID, withdrawalCommand);
    }

    @Override
    public WithdrawalResponse updateWithdrawal(Long profileId, Long withdrawalId, UpdateWithdrawalCommand withdrawalCommand) {
        return balanceClient.updateWithdrawal(profileId, withdrawalId, withdrawalCommand);
    }

    @Override
    @Cacheable(value = "getBalanceReservation")
    public WithdrawalResponse getBalanceReservation(Long balanceReservationId) {
        return balanceClient.getBalanceReservation(balanceReservationId);
    }

    @Override
    @Cacheable(value = "getBalance")
    public Optional<BalanceValue> getBalance(Long profileId, Long balanceId) {
        return balanceClient.getBalance(profileId, balanceId);
    }

    @Override
    @Cacheable(value = "getMultiCurrencyAccountById")
    public Optional<MultiCurrencyAccount> getMultiCurrencyAccountById(Long profileId, Long accountId) {
        return balanceClient.getMultiCurrencyAccountById(profileId, accountId);
    }

    @Override
    public ConversionResponse moneyMovementForProfile(Long profileId, UUID idempotenceUUID, MovementCommand movementCommand) {
        return balanceClient.moneyMovementForProfile(profileId, idempotenceUUID, movementCommand);
    }

    @Override
    public Optional<MultiCurrencyAccountsResponse> getMultiCurrencyAccounts(Long profileId) {
        return balanceClient.getMultiCurrencyAccounts(profileId);
    }

    @Override
    public BalanceValue openBalance(Long profileId, OpenBalanceV4Command command, UUID idempotencyId) {
        return balanceClient.openBalance(profileId, command, idempotencyId);
    }

    @Override
    public AccountResponse accountByProfileId(Long profileId) {
        return balanceClient.accountByProfileId(profileId);
    }

}
