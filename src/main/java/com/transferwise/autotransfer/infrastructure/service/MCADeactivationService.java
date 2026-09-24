package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient;
import com.transferwise.deposit.api.vo.DepositAccount;
import com.wise.balance.interfaces.command.UpdateAccountCommand;

import java.util.function.Predicate;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Service
@Slf4j
@AllArgsConstructor
public class MCADeactivationService {

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final DepositAccountClient depositAccountClient;

    public void deactivate(Long profileId) {
        log.info("[MCADeactivationService] Deactivating {}", profileId);
        balanceClient.updateAccount(profileId, new UpdateAccountCommand(false));
    }

    public void activate(Long profileId) {
        log.info("[MCADeactivationService] Activating mca for {}", profileId);
        balanceClient.updateAccount(profileId, new UpdateAccountCommand(true));

        log.info("[MCADeactivationService] Activating account-details for {}", profileId);
        depositAccountClient.getAccounts(profileId)
            .stream()
            .filter(Predicate.not(DepositAccount::getActive))
            .filter(Predicate.not(DepositAccount::getDeprecated))
            .forEach(a -> depositAccountClient.activateAccount(profileId, a.getId()));
    }

    /**
     * Activates MCA and eligible deposit accounts, logging and ignoring HTTP 422 activation failures.
     * All other failures, including MCA activation and deposit account lookup failures, propagate.
     */
    public void activateMcaWithSafeDepositAccountActivation(Long profileId) {
        log.info("[MCADeactivationService] Activating MCA for {}", profileId);
        balanceClient.updateAccount(profileId, new UpdateAccountCommand(true));

        depositAccountClient.getAccounts(profileId)
            .stream()
            .filter(Predicate.not(DepositAccount::getActive))
            .filter(Predicate.not(DepositAccount::getDeprecated))
            .forEach(a -> safeActivateDepositAccount(profileId, a.getId()));
    }

    private void safeActivateDepositAccount(Long profileId, Long accountId) {
        try {
            depositAccountClient.activateAccount(profileId, accountId);
        } catch (WebClientResponseException exception) {
            if (exception.getStatusCode().value() != 422) {
                throw exception;
            }
            log.warn("[MCADeactivationService] Ignoring HTTP 422 activating deposit account {} for profile {}", accountId, profileId, exception);
        }
    }
}
