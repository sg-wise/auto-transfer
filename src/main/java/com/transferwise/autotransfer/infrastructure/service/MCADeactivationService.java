package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.deposit.api.vo.DepositAccount;
import com.wise.balance.interfaces.command.UpdateAccountCommand;
import java.util.function.Predicate;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@AllArgsConstructor
public class MCADeactivationService {
    private static final String REACTIVATE_ACCOUNT_DETAILS = "reactivate_account_details";

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final DepositAccountClient depositAccountClient;
    private final FeatureServiceClient featureServiceClient;

    public void deactivate(Long profileId) {
        log.info("[MCADeactivationService] Deactivating {}", profileId);
        balanceClient.updateAccount(profileId, new UpdateAccountCommand(false));
    }

    public void activate(Long profileId) {
        log.info("[MCADeactivationService] Activating {}", profileId);
        balanceClient.updateAccount(profileId, new UpdateAccountCommand(true));
        if (featureServiceClient.assignForProfile(REACTIVATE_ACCOUNT_DETAILS, profileId)) {
            log.info("[MCADeactivationService] Activating account-details for {}", profileId);
            depositAccountClient.getAccounts(profileId)
                .stream()
                .filter(Predicate.not(DepositAccount::getActive))
                .filter(Predicate.not(DepositAccount::getDeprecated))
                .forEach(a -> depositAccountClient.activateAccount(profileId, a.getId()));
        } else {
            log.info("[MCADeactivationService] feature-flag to activate account-details switched off for profile {}", profileId);
        }
    }
}
