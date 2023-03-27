package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Slf4j
@Service
public class ExcessMoneyTransferService {
    @Autowired
    private ExcessMoneyConditionService excessMoneyConditionService;
    @Autowired
    private AsiaGatewayClient asiaGatewayClient;

    public ExcessMoneyTransfer getExcessMoneyTransfer(Long profileId, SiteCurrency currency) {

        Optional<ExcessMoney> excessMoney = excessMoneyConditionService.getExcessMoney(
            profileId,
            currency);

        if (excessMoney.isEmpty()) {
            log.info("[EXCESS MONEY] Balance for profile={} is below the threshold", profileId);
            return null;
        }

        log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
            profileId,
            excessMoney.get().getExcessAmount().getValue().toString(),
            excessMoney.get().getExcessAmount().getCurrency().getCode());

        ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(profileId);
        Long recipientId = excessMoneyAccount == null ? null : excessMoneyAccount.getRecipientId();

        if (recipientId == null) {
            throw new MissingExcessMoneyRecipientException(profileId, excessMoney.get());
        }

        return new ExcessMoneyTransfer(excessMoney.get(), excessMoneyAccount, recipientId);
    }
}
