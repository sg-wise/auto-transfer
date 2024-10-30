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
}
