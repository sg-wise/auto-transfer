package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.v2.DepositEvent;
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
    private NotificationService notificationService;

    @Autowired
    private AsiaGatewayClient asiaGatewayClient;

    public ExcessMoneyTransfer getExcessMoneyTransfer(DepositEvent event) {

        Optional<ExcessMoney> excessMoney = excessMoneyConditionService.getExcessMoney(
            event.getProfileId(),
            event.getTarget().getAmount().getCurrency());

        if (!excessMoney.isPresent()) {
            log.info("[EXCESS MONEY] Balance for profile={} is below the threshold", event.getProfileId());
            return null;
        }

        log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
                event.getProfileId(),
                excessMoney.get().getExcessAmount().getValue().toString(),
                excessMoney.get().getExcessAmount().getCurrency().getCode());

        ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(event.getProfileId());
        Long recipientId = excessMoneyAccount == null ? null : excessMoneyAccount.getRecipientId();

        if (recipientId == null) {
            throw new MissingExcessMoneyRecipientException(event.getProfileId(), excessMoney.get());
        }

        return new ExcessMoneyTransfer(excessMoney.get(), excessMoneyAccount, recipientId);
    }

    private void notifySkippedTransferSlack(ExcessMoney excessMoney, Long profileId, Long recipientId) {
        String slackMessage = String.format(
                "Skipped excess money transfer of %s %s to recipient %d for profile %d (feature turned off)",
                excessMoney.getExcessAmount().getValue().toString(),
                excessMoney.getExcessAmount().getCurrency().getCode(),
                recipientId,
                profileId);
        notificationService.notify(slackMessage);
    }
}
