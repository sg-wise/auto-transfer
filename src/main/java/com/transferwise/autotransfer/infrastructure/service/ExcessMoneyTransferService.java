package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Slf4j
@Service
public class ExcessMoneyTransferService {
    private static final String EXCESS_MONEY_FEATURE = "excess_money_feature";

    @Autowired
    private ExcessMoneyConditionService excessMoneyConditionService;

    @Autowired
    private FeatureServiceClient featureServiceClient;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AsiaGatewayClient asiaGatewayClient;

    public ExcessMoneyTransfer getExcessMoneyTransfer(DepositEvent event) {
        MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                event.getProfileId(),
                event.getAmount().getCurrency());
        if (excessMoney.getValue().compareTo(BigDecimal.ZERO) <= 0) {
            log.info("[EXCESS MONEY] Balance for profile {} is below the threshold", event.getProfileId());
            return null;
        }

        log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
                event.getProfileId(),
                excessMoney.getValue().toString(),
                excessMoney.getCurrency().getCode());

        ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(event.getProfileId());
        Long recipientId = excessMoneyAccount == null ? null : excessMoneyAccount.getRecipientId();

        if (recipientId == null) {
            log.info("[EXCESS MONEY] Missing excess money recipient for profile {}", event.getProfileId());
            notifyMissingRecipientSlack(excessMoney, event.getProfileId());
            return null;
        }

        if (!featureServiceClient.isEnabledForProfile(EXCESS_MONEY_FEATURE, event.getProfileId())) {
            log.info("[EXCESS MONEY] Excess money transfers are disabled for profile {}", event.getProfileId());
            notifySkippedTransferSlack(excessMoney, event.getProfileId(), recipientId);
            return null;
        }

        return new ExcessMoneyTransfer(excessMoney, excessMoneyAccount, recipientId);
    }

    private void notifyMissingRecipientSlack(MoneyValue excessMoney, Long profileId) {
        String slackMessage = String.format(
                "Missing excess money recipient for excess money transfer of %s %s for profile %d",
                excessMoney.getValue().toString(),
                excessMoney.getCurrency().getCode(),
                profileId);
        notificationService.notify(slackMessage);
    }

    private void notifySkippedTransferSlack(MoneyValue excessMoney, Long profileId, Long recipientId) {
        String slackMessage = String.format(
                "Skipped excess money transfer of %s %s to recipient %d for profile %d (feature turned off)",
                excessMoney.getValue().toString(),
                excessMoney.getCurrency().getCode(),
                recipientId,
                profileId);
        notificationService.notify(slackMessage);
    }
}
