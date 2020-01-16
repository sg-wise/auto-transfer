package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Slf4j
@Component
public class ExcessMoneyTransferPipeline implements AutoTransferPipeline<StepEvent> {

    private static final String EXCESS_MONEY_FEATURE = "excess_money_feature";
    private static final String PAYMENT_REFERENCE = "Transfer of your TransferWise balance excess";

    @Autowired
    private ExcessMoneyConditionService excessMoneyConditionService;

    @Autowired
    private FeatureServiceClient featureServiceClient;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AsiaGatewayClient asiaGatewayClient;

    @Autowired
    private AccountDetailsClient accountDetailsClient;

    @Autowired
    private QuoteClient quoteClient;

    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;

    @Autowired
    private TransferClient transferClient;

    @Autowired
    PayinServiceClient payinServiceClient;

    @Override
    public void process(StepEvent event, UUID transferId) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, transferId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID uniqueTransferId) {
        MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                event.getProfileId(),
                event.getAmount().getCurrency(),
                event.getAvailableBalancesAfter());
        if (excessMoney.getValue().compareTo(BigDecimal.ZERO) <= 0) {
            log.info("[EXCESS MONEY] Balance for profile {} is below the threshold", event.getProfileId());
            return;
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
            return;
        }

        if (!featureServiceClient.isEnabledForProfile(EXCESS_MONEY_FEATURE, event.getProfileId())) {
            log.info("[EXCESS MONEY] Excess money transfers are disabled for profile {}", event.getProfileId());
            notifySkippedTransferSlack(excessMoney, event.getProfileId(), recipientId);
            return;
        }

        try {
            Long transferId = transferExcessMoney(event, excessMoney, excessMoneyAccount, uniqueTransferId);
            if (transferId != null)
                notifySuccessSlack(excessMoney, event.getProfileId(), recipientId, transferId);
            else
                notifyFailureSlack(excessMoney, event.getProfileId(), recipientId);
        } catch (Exception ex) {
            notifyFailureSlack(excessMoney, event.getProfileId(), recipientId);
            throw ex;
        }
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

    private void notifySuccessSlack(MoneyValue excessMoney, Long profileId, Long recipientId, Long transferId) {
        String slackMessage = String.format(
                    "Excess money transfer %d of %s %s to recipient %d created for profile %d",
                    transferId,
                    excessMoney.getValue().toString(),
                    excessMoney.getCurrency().getCode(),
                    recipientId,
                    profileId);
        notificationService.notify(slackMessage);
    }

    private void notifyFailureSlack(MoneyValue excessMoney, Long profileId, Long recipientId) {
        String slackMessage = String.format(
                "Failed to send excess money transfer of %s %s to recipient %d created for profile %d",
                excessMoney.getValue().toString(),
                excessMoney.getCurrency().getCode(),
                recipientId,
                profileId);
        notificationService.notify(slackMessage);
    }

    private Long transferExcessMoney(DepositEvent event, MoneyValue excessMoney, ExcessMoneyAccountModel excessMoneyAccount, UUID uniqueTransferId) {
        // Retrieve the recipient
        Account recipientAccount = accountDetailsClient.getAccount(excessMoneyAccount.getRecipientId());
        if (recipientAccount == null) {
            log.warn("[EXCESS MONEY] Failed to retrieve account {} for profile {}",
                    excessMoneyAccount.getRecipientId(),
                    event.getProfileId());
            return null;
        }

        // Verify the ownership
        Profile profile = profileClient.getProfileById(event.getProfileId());
        if (recipientAccount.getProfileId() != event.getProfileId()) {
            log.warn("[EXCESS MONEY] Recipient {} belongs to profile {}  and not profile {}",
                    excessMoneyAccount.getRecipientId(),
                    recipientAccount.getProfileId(),
                    event.getProfileId());
            throw new OwnershipException(recipientAccount.getId(), profile);
        }

        // Retrieve the quote
        QuoteClient.QuoteResponse quote = quoteClient.newQuote(
                excessMoney.getCurrency(),
                SiteCurrency.findByCode(recipientAccount.getCurrency()),
                excessMoney.getValue(),
                profile);

        // Create the transfer
        Long transferId = transferClient.createTransfer(
                quote,
                excessMoneyAccount.getRecipientId(),
                profile.getUserId(),
                PAYMENT_REFERENCE,
                uniqueTransferId);

        // Make the payment
        payinServiceClient.makePayment(transferId);

        // Return the transfer id
        log.info("[EXCESS MONEY] Excess money transfer {} of {} {} to recipient {} created for profile {}",
                transferId,
                excessMoney.getValue(),
                excessMoney.getCurrency(),
                excessMoneyAccount.getRecipientId(),
                event.getProfileId());
        return transferId;
    }
}
