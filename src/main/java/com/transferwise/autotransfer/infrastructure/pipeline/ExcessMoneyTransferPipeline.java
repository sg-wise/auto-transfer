package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import ee.tw.rate.api.RateException;
import ee.tw.rate.api.SimpleRateClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
public class ExcessMoneyTransferPipeline implements AutoTransferPipeline<StepEvent> {

    private static final String PAYMENT_REFERENCE = "Excess money";
    private static final String USD_PAYMENT_REFERENCE = "TW";
    private static final String BALANCE_PAY_METHOD = "BALANCE";

    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AccountDetailsClient accountDetailsClient;

    @Autowired
    private QuoteClient quoteClient;

    @Autowired
    @Qualifier("cached")
    private BalanceClient balanceClient;

    @Autowired
    private SimpleRateClient rateClient;

    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;

    @Autowired
    private TransferClient transferClient;

    @Autowired
    private PayinServiceClient payinServiceClient;

    @Override
    public void process(StepEvent event, UUID transferId) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, transferId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID uniqueTransferId) {
        ExcessMoneyTransfer excessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(event);
        if (excessMoneyTransfer == null) {
            log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", event.getProfileId());
            return;
        }

        MoneyValue excessMoney = excessMoneyTransfer.getExcessMoney();
        ExcessMoneyAccountModel excessMoneyAccount = excessMoneyTransfer.getExcessMoneyAccount();
        Long recipientId = excessMoneyTransfer.getRecipientId();
        try {
            Long transferId = transferExcessMoney(event, excessMoney, excessMoneyAccount, uniqueTransferId);
            if (transferId != null)
                notifySuccessSlack(excessMoney, event.getProfileId(), recipientId, transferId);
            else
                notifySkipSlack(excessMoney, event.getProfileId(), recipientId);
        } catch (Exception ex) {
            notifyFailureSlack(excessMoney, event.getProfileId(), recipientId);
            throw ex;
        }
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

    private void notifySkipSlack(MoneyValue excessMoney, Long profileId, Long recipientId) {
        String slackMessage = String.format(
                "Skipping excess money transfer of %s %s to recipient %d for profile %d (money already moved)",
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
        if (recipientAccount.getCreatorId() != profile.getUserId()) {
            log.warn("[EXCESS MONEY] Recipient {} belongs to user {} and not user {}",
                    excessMoneyAccount.getRecipientId(),
                    recipientAccount.getCreatorId(),
                    profile.getUserId());
            throw new OwnershipException(recipientAccount.getId(), profile);
        }

        // Retrieve the quote
        QuoteClient.QuoteResponse quote = quoteClient.newQuote(
                excessMoney.getCurrency(),
                SiteCurrency.findByCode(recipientAccount.getCurrency()),
                excessMoney.getValue(),
                profile);

        // Retrieve and check the available balance
        // If the customer has already moved her balance, we just a notification on Slack and don't need to create
        // the excess money transfer. This can happen when a customer receives deposits in two currencies
        // and moves money from one balance. When this happens, we don't need to create a transfer for the balance
        // already moved and the deposit event on the other currency will trigger a transfer on the other balance.
        BigDecimal quoteFee = getQuoteFee(quote);
        BigDecimal availableBalance = checkAvailableBalance(excessMoney, event.getProfileId(), quoteFee).getValue();
        if (availableBalance.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }

        // Recompute the quote if the balance is lower than the excess money
        MoneyValue transferredMoney = excessMoney;
        if (availableBalance.compareTo(excessMoney.getValue()) < 0) {
            quote = quoteClient.newQuote(
                    excessMoney.getCurrency(),
                    SiteCurrency.findByCode(recipientAccount.getCurrency()),
                    availableBalance,
                    profile);
            transferredMoney.setValue(availableBalance);
        }

        // Create the transfer
        String paymentReference = recipientAccount.getCurrency().equals("USD") ? USD_PAYMENT_REFERENCE : PAYMENT_REFERENCE;
        Long transferId = transferClient.createTransfer(
                quote,
                excessMoneyAccount.getRecipientId(),
                profile.getUserId(),
                paymentReference,
                paymentReference,
                uniqueTransferId);

        // Make the payment
        payinServiceClient.makePayment(transferId);

        // Return the transfer id
        log.info("[EXCESS MONEY] Excess money transfer {} of {} {} to recipient {} created for profile {}",
                transferId,
                transferredMoney.getValue(),
                transferredMoney.getCurrency(),
                excessMoneyAccount.getRecipientId(),
                event.getProfileId());
        return transferId;
    }

    private BigDecimal getQuoteFee(QuoteClient.QuoteResponse quoteResponse) {
        List<QuoteClient.PaymentOptionResponse> paymentOptions = Optional.ofNullable(quoteResponse)
                .map(QuoteClient.QuoteResponse::getPaymentOptions).orElse(new ArrayList<>());

        QuoteClient.PaymentOptionResponse paymentOption = paymentOptions.stream()
                .filter(option -> option.getPayIn().equals(BALANCE_PAY_METHOD))
                .findFirst()
                .orElseThrow(() -> new PaymentOptionNotFoundException(
                        "Paying with the balance is not valid for profile " + quoteResponse.getProfile()));

        return Optional.ofNullable(paymentOption.getFee()).orElse(new QuoteClient.FeeResponse(BigDecimal.ZERO)).getTotal();
    }

    private MoneyValue checkAvailableBalance(MoneyValue excessMoney, Long profileId, BigDecimal quoteFee) {
        BigDecimal availableBalance = getAvailableBalance(excessMoney, profileId).getValue().subtract(quoteFee);
        BigDecimal exchangeRate;
        try {
            exchangeRate = BigDecimal.valueOf(rateClient.getRate(excessMoney.getCurrency(), SiteCurrency.SGD).getValue());
        } catch (RateException e) {
            log.warn("[EXCESS MONEY] Failed to retrieve rate: {}", e);
            exchangeRate = BigDecimal.ONE;
        }
        BigDecimal sgdAvailableBalance = availableBalance.multiply(exchangeRate);

        // Check that the available balance is at least 10 SGD
        if (sgdAvailableBalance.compareTo(BigDecimal.TEN) <= 0) {
            log.info("[EXCESS MONEY] The {} balance is {}, which is too low for profile {}",
                    excessMoney.getCurrency(),
                    availableBalance,
                    profileId);
            return new MoneyValue(BigDecimal.ZERO, excessMoney.getCurrency());
        }

        // Return the available balance
        return new MoneyValue(availableBalance, excessMoney.getCurrency());
    }

    private MoneyValue getAvailableBalance(MoneyValue excessMoney, Long profileId) {
        Optional<AccountResponse> accountResponse = balanceClient.getActiveAccount(profileId);
        Optional<MoneyValue> availableBalance = accountResponse.get().getBalances().stream()
                .filter(balance -> balance.getAmount().getCurrency() == excessMoney.getCurrency())
                .map(balance -> balance.getAmount())
                .findFirst();
        if (!availableBalance.isPresent()) {
            return new MoneyValue(BigDecimal.ZERO, excessMoney.getCurrency());
        }

        return availableBalance.get();
    }
}
