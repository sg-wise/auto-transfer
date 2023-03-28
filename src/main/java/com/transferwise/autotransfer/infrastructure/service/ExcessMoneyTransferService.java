package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.fx.payment.SiteCurrency;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class ExcessMoneyTransferService {
    @Autowired
    private ExcessMoneyConditionService excessMoneyConditionService;

    @Autowired
    private AsiaGatewayClient asiaGatewayClient;

    public List<ExcessMoneyTransfer> getExcessMoneyTransferList(Long profileId, SiteCurrency currency) {

        List<ExcessMoney> excessBalances = excessMoneyConditionService.getExcessMoneyList(
            profileId,
            currency);

        if (excessBalances.isEmpty()) {
            log.info("[EXCESS MONEY] Balance for profile={} is below the threshold", profileId);
            return List.of();
        }
        List<ExcessMoneyTransfer> excessMoneyTransfers = new ArrayList<>(excessBalances.size());
        excessBalances.forEach(e -> {
            log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
                e.getProfile().getId(),
                e.getExcessAmount().getValue().toString(),
                e.getExcessAmount().getCurrency().getCode());
            ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(e.getProfile().getId());
            Long recipientId = excessMoneyAccount == null ? null : excessMoneyAccount.getRecipientId();

            excessMoneyTransfers.add(new ExcessMoneyTransfer(e, excessMoneyAccount, recipientId));
        });
        return excessMoneyTransfers;
    }
}
