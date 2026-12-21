package com.transferwise.autotransfer.client.balance;

import com.transferwise.balance.presentation.api.models.*;
import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.command.UpdateWithdrawalCommand;
import com.wise.balance.interfaces.command.MovementCommand;
import com.wise.balance.interfaces.command.OpenBalanceV4Command;
import com.wise.balance.interfaces.command.UpdateAccountCommand;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.query.GetAvailableFundsQuery;
import com.wise.balance.interfaces.response.*;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface BalanceClient {

    Mono<EligibilityResponse> getBorderlessEligibility(Long profileId);

    boolean isProfileReceiveOnlyEligible(Long profileId);

    Optional<AccountResponse> getActiveAccount(Long profileId);

    Optional<AccountResponse> updateAccount(Long profileId, UpdateAccountCommand command);

    List<BalanceValue> getProfileBalances(Long profileId, BalancesQuery query);

    AvailableFundsResponse getAvailableFunds(Long profileId, GetAvailableFundsQuery query);

    WithdrawalResponse createWithdrawal(Long profileId, UUID idempotenceUUID, CreateWithdrawalCommand withdrawalCommand);

    WithdrawalResponse updateWithdrawal(Long profileId, Long withdrawalId, UpdateWithdrawalCommand withdrawalCommand);

    WithdrawalResponse getBalanceReservation(Long balanceReservationId);

    Optional<BalanceValue> getBalance(Long profileId, Long balanceId);

    Optional<MultiCurrencyAccount> getMultiCurrencyAccountById(Long profileId, Long accountId);

    ConversionResponse moneyMovementForProfile(Long profileId, UUID idempotenceUUID, MovementCommand movementCommand);

    Optional<MultiCurrencyAccountsResponse> getMultiCurrencyAccounts(Long profileId);

    BalanceValue openBalance(Long profileId, OpenBalanceV4Command command, UUID idempotencyId);

    AccountResponse accountByProfileId(Long profileId);
}
