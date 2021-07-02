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
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.event.v2.StepEvent;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue;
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
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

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
    public void process(StepEvent event, UUID transferId, long processingTriesCount) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, transferId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID uniqueTransferId) {
        try {
            ExcessMoneyTransfer excessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(event);
            if (excessMoneyTransfer == null) {
                log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", event.getProfileId());
                return;
            }

            MoneyValue excessAmount = excessMoneyTransfer.getExcessMoney().getExcessAmount();
            ExcessMoneyAccountModel excessMoneyAccount = excessMoneyTransfer.getExcessMoneyAccount();
            Long recipientId = excessMoneyTransfer.getRecipientId();

            try {
                Long transferId = transferExcessMoney(event, excessAmount, excessMoneyAccount, uniqueTransferId);
                if (transferId != null) {
                    notifySuccessSlack(excessAmount, event.getProfileId(), recipientId, transferId);
                } else {
                    notifySkipSlack(excessAmount, event.getProfileId(), recipientId);
                }
            } catch (Exception ex) {
                notifyFailureSlack(excessAmount, event.getProfileId(), recipientId);
                throw ex;
            }

        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException){
            missingExcessMoneyRecipientException.print();
            notifyMissingRecipientSlack(missingExcessMoneyRecipientException.getExcessMoney(), event.getProfileId());
            return;
        }
    }

    private void notifySuccessSlack(MoneyValue excessMoney, Long profileId, Long recipientId, Long transferId) {
        String slackMessage = String.format(
                    "Excess money transfer %d of %s %s to recipient %d created for profile %d",
                    transferId,
                    formatMoneyForSlack(excessMoney.getValue()),
                    excessMoney.getCurrency().getCode(),
                    recipientId,
                    profileId);
        notificationService.notify(slackMessage);
    }

    private void notifySkipSlack(MoneyValue excessMoney, Long profileId, Long recipientId) {
        String slackMessage = String.format(
                "Skipping excess money transfer of %s %s to recipient %d for profile %d (money already moved)",
                formatMoneyForSlack(excessMoney.getValue()),
                excessMoney.getCurrency().getCode(),
                recipientId,
                profileId);
        notificationService.notify(slackMessage);
    }

    private void notifyMissingRecipientSlack(ExcessMoney excessMoney, Long profileId) {
        String slackMessage = String.format(
                "Missing excess money recipient for excess money transfer of %s %s for profile %d",
                formatMoneyForSlack(excessMoney.getExcessAmount().getValue()),
                excessMoney.getExcessAmount().getCurrency().getCode(),
                profileId);
        notificationService.notify(slackMessage);
    }

    private void notifyFailureSlack(MoneyValue excessMoney, Long profileId, Long recipientId) {
        String slackMessage = String.format(
                "Failed to send excess money transfer of %s %s to recipient %d created for profile %d",
                formatMoneyForSlack(excessMoney.getValue()),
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
        if (!recipientAccount.getCreatorId().equals(profile.getUserId())) {
            log.warn("[EXCESS MONEY] Recipient {} belongs to user {} and not user {}",
                    excessMoneyAccount.getRecipientId(),
                    recipientAccount.getCreatorId(),
                    profile.getUserId());
            throw new OwnershipException(recipientAccount.getId(), profile);
        }

        // Find the best available balance. It can be different from the deposit balance when the users converted
        // their money and the balance of the deposit currency is too low.
        SiteCurrency recipientCurrency = SiteCurrency.findByCode(recipientAccount.getCurrency());
        QuoteClient.QuoteResponse bestQuote = findBestQuote(excessMoney, profile, recipientCurrency);
        if (bestQuote == null) {
            return null;
        }

        // Create the transfer
        String paymentReference = recipientAccount.getCurrency().equals("USD") ? USD_PAYMENT_REFERENCE : PAYMENT_REFERENCE;
        Long transferId = transferClient.createTransfer(
                bestQuote,
                excessMoneyAccount.getRecipientId(),
                profile.getUserId(),
                paymentReference,
                paymentReference,
                uniqueTransferId);

        // Make the payment
        payinServiceClient.makePayment(transferId);

        // Return the transfer id
        MoneyValue source = getQuoteSource(bestQuote);
        log.info("[EXCESS MONEY] Excess money transfer {} of {} {} to recipient {} created for profile {}",
                transferId,
                source.getValue(),
                source.getCurrency(),
                excessMoneyAccount.getRecipientId(),
                event.getProfileId());
        return transferId;
    }

    private QuoteClient.PaymentOptionResponse getBalancePaymentOption(QuoteClient.QuoteResponse quoteResponse) {
        List<QuoteClient.PaymentOptionResponse> paymentOptions = Optional.ofNullable(quoteResponse)
                .map(QuoteClient.QuoteResponse::getPaymentOptions).orElse(new ArrayList<>());

        return paymentOptions.stream()
                .filter(option -> option.getPayIn().equals(BALANCE_PAY_METHOD))
                .findFirst()
                .orElseThrow(() -> new PaymentOptionNotFoundException(
                        "Paying with the balance is not valid for profile " + quoteResponse.getProfile()));
    }

    private BigDecimal getQuoteFee(QuoteClient.QuoteResponse quoteResponse) {
        QuoteClient.PaymentOptionResponse paymentOptionResponse = getBalancePaymentOption(quoteResponse);
        return Optional.ofNullable(paymentOptionResponse.getFee()).orElse(new QuoteClient.FeeResponse(BigDecimal.ZERO)).getTotal();
    }

    private MoneyValue getQuoteSource(QuoteClient.QuoteResponse quoteResponse) {
        QuoteClient.PaymentOptionResponse paymentOptionResponse = getBalancePaymentOption(quoteResponse);
        return new MoneyValue(paymentOptionResponse.getSourceAmount(), paymentOptionResponse.getSourceCurrency());
    }

    private QuoteClient.QuoteResponse findBestQuote(MoneyValue excessMoney, Profile profile, SiteCurrency recipientCurrency) {
        // Compute the quote
        QuoteClient.QuoteResponse quote = quoteClient.newQuote(
                excessMoney.getCurrency(),
                recipientCurrency,
                excessMoney.getValue(),
                profile);
        BigDecimal quoteFee = getQuoteFee(quote);

        // Check whether we can use the balance of the deposit currency
        Optional<AccountResponse> accountResponse = balanceClient.getActiveAccount(profile.getId());
        Map<SiteCurrency, MoneyValue> balanceMap = accountResponse.get().getBalances().stream()
                .collect(Collectors.toMap(balance -> balance.getAmount().getCurrency(), BalanceWithBankDetailsValue::getAmount));
        MoneyValue depositCurrencyBalance = balanceMap.get(excessMoney.getCurrency());
        MoneyValue balanceAfterFee = getBalanceAfterFee(excessMoney, quoteFee, depositCurrencyBalance);
        if (balanceAfterFee.getValue().compareTo(excessMoney.getValue()) > 0) {
            return quote;
        }

        // Find which currencies have enough balance
        BigDecimal excessMoneyWithFee = excessMoney.getValue().add(quoteFee);
        List<Map.Entry<SiteCurrency, BigDecimal>> convertedBalanceList = new ArrayList<>();
        Map<SiteCurrency, BigDecimal> excessMoneyMap = new HashMap<>();
        Map<SiteCurrency, BigDecimal> exchangeRateMap = new HashMap<>();
        List<SiteCurrency> bestBalanceCurrencyList = new ArrayList<>();
        for (MoneyValue balance : balanceMap.values()) {
            try {
                BigDecimal exchangeRate = BigDecimal.valueOf(rateClient.getRate(balance.getCurrency(), excessMoney.getCurrency()).getValue());
                BigDecimal convertedBalance = balance.getValue().multiply(exchangeRate);
                exchangeRateMap.put(balance.getCurrency(), exchangeRate);
                convertedBalanceList.add(new AbstractMap.SimpleEntry<>(balance.getCurrency(), convertedBalance));
                excessMoneyMap.put(balance.getCurrency(), excessMoney.getValue().divide(exchangeRate, MathContext.DECIMAL32));
                if (convertedBalance.compareTo(excessMoneyWithFee) > 0) {
                    bestBalanceCurrencyList.add(balance.getCurrency());
                }
            } catch (RateException e) {
                log.warn("[EXCESS MONEY] Failed to retrieve rate: {}", e);
            }
        }

        // Find the currency with the highest balance if all the balances are too low
        if (bestBalanceCurrencyList.size() == 0) {
            if (convertedBalanceList.size() == 0) {
                return null;
            }
            Collections.sort(convertedBalanceList, Collections.reverseOrder(Map.Entry.comparingByValue()));
            bestBalanceCurrencyList.add(convertedBalanceList.get(0).getKey());
        }

        // Find the currency with the lowest fee
        MoneyValue lowestFee = new MoneyValue(BigDecimal.valueOf(-1), bestBalanceCurrencyList.get(0));
        BigDecimal lowestFeeInExcessMoneyCurrency = BigDecimal.valueOf(-1);
        QuoteClient.QuoteResponse bestQuote = null;
        for (SiteCurrency currency : bestBalanceCurrencyList) {
            quote = quoteClient.newQuote(
                    currency,
                    recipientCurrency,
                    excessMoneyMap.get(currency),
                    profile);
            BigDecimal currencyQuoteFee = getQuoteFee(quote);
            BigDecimal excessMoneyCurrencyQuoteFee = currencyQuoteFee.multiply(exchangeRateMap.get(currency));
            if (lowestFee.getValue().compareTo(BigDecimal.ZERO) < 0
                    || excessMoneyCurrencyQuoteFee.compareTo(lowestFeeInExcessMoneyCurrency) < 0) {
                lowestFeeInExcessMoneyCurrency = excessMoneyCurrencyQuoteFee;
                lowestFee = new MoneyValue(currencyQuoteFee, currency);
                bestQuote = quote;
            }
        }

        // Return the excess money in the currency with the lowest fee
        MoneyValue availableBalance = balanceMap.get(lowestFee.getCurrency());
        BigDecimal availableBalanceAfterFee = availableBalance.getValue().subtract(lowestFee.getValue());
        if (availableBalanceAfterFee.compareTo(excessMoneyMap.get(lowestFee.getCurrency())) > 0) {
            return bestQuote;
        }
        return quoteClient.newQuote(
                    lowestFee.getCurrency(),
                    recipientCurrency,
                    availableBalanceAfterFee,
                    profile);
    }

    private MoneyValue getBalanceAfterFee(MoneyValue excessMoney, BigDecimal quoteFee, MoneyValue availableBalance) {
        // Check whether the balance of the deposit currency exists
        if (availableBalance == null) {
            return new MoneyValue(BigDecimal.ZERO, excessMoney.getCurrency());
        }

        // Check whether the available balance is larger the fee
        BigDecimal availableBalanceAfterFee = availableBalance.getValue().subtract(quoteFee);
        if (availableBalanceAfterFee.compareTo(excessMoney.getValue()) > 0) {
            return new MoneyValue(availableBalanceAfterFee, excessMoney.getCurrency());
        }

        return new MoneyValue(BigDecimal.ZERO, excessMoney.getCurrency());
    }

    private BigDecimal formatMoneyForSlack(BigDecimal bd) {
        return bd.setScale(2, RoundingMode.UP);
    }
}
