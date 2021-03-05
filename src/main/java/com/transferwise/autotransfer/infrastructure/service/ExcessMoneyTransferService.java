package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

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

        Optional<ExcessMoney> excessMoney = excessMoneyConditionService.getTriggeredExcessMoneyRefundRule(
                event.getProfileId(),
                event.getTarget().getAmount().getCurrency());

        if (!excessMoney.isPresent()) {
            log.info("[EXCESS MONEY] Balance for profile={} is below the threshold", event.getProfileId());
            return null;
        }
;
        log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
                event.getProfileId(),
                excessMoney.get().getExcessAmount().getValue().toString(),
                excessMoney.get().getExcessAmount().getCurrency().getCode());

        ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(event.getProfileId());
        Long recipientId = excessMoneyAccount == null ? null : excessMoneyAccount.getRecipientId();

        if (recipientId == null) {
            throw new MissingExcessMoneyRecipientException(event.getProfileId(), excessMoney.get());
        }

        if (!featureServiceClient.isEnabledForProfile(EXCESS_MONEY_FEATURE, event.getProfileId())) {
            log.info("[EXCESS MONEY] Excess money transfers are disabled for profile {}", event.getProfileId());
            notifySkippedTransferSlack(excessMoney.get(), event.getProfileId(), recipientId);
            return null;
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
