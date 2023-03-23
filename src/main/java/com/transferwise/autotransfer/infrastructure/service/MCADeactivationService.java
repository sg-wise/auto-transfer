package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.wise.balance.interfaces.command.UpdateAccountCommand;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class MCADeactivationService {
    private final BalanceClient balanceClient;

    public void deactivate(Long profileId) {
        balanceClient.updateAccount(profileId, new UpdateAccountCommand(false));
    }

    public void activate(Long profileId) {
        balanceClient.updateAccount(profileId, new UpdateAccountCommand(true));
    }
}
