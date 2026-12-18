package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.BalanceFundingRequest;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.ExcessMoneyTransferCheckEvent;
import com.transferwise.autotransfer.model.ExcessMoneyTransferFailedEvent;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.AssociatedUser;
import com.transferwise.profile.interfaces.BusinessProfile;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.TaskDataSerializer;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import ee.tw.rate.core.RateException;
import ee.tw.rate.core.SimpleRateClient;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ExcessMoneyTransferPipeline {

    private static final Long MAX_RETRIES = 2L;
    private static final String PAYMENT_REFERENCE = "Excess money";
    private static final String USD_PAYMENT_REFERENCE = "TW";
    private static final String BALANCE_PAY_METHOD = "BALANCE";
    private static final String TIGER_BROKERS_CARDS = "tigerbrokers-cards";
    private static final Set<String> BYPASS_EXCESS_MONEY_ACCOUNT_OWNERSHIP_CHECK_PARTNERS = new HashSet<>(Set.of(TIGER_BROKERS_CARDS));
    private final Map<String, SiteCurrency> PARTNER_EXCESS_MONEY_TARGET_CURRENCY = Map.ofEntries(
        Map.entry(TIGER_BROKERS_CARDS, SiteCurrency.SGD)
    );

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
    private PublicTransferClient publicTransferClient;

    @Autowired
    private PayinServiceClient payinServiceClient;

    @Autowired
    private SessionBalanceFundingToggle sessionBalanceFundingToggle;

    @Autowired
    private ITasksService tasksService;

    @Autowired
    private TaskDataSerializer taskDataSerializer;

    @Autowired
    private ISystemOptionService systemOptionService;

    public void process(Long depositProfileId, Long excessMoneyProfileId, SiteCurrency depositCurrency, UUID uniqueTransferId, Long processingTriesCount) {
        Optional<ExcessMoneyTransfer> maybeExcessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(depositProfileId, depositCurrency);
        if (maybeExcessMoneyTransfer.isEmpty() || !maybeExcessMoneyTransfer.get().getExcessMoney().getProfile().getId()
            .equals(excessMoneyProfileId)) {
            log.info("[EXCESS MONEY] No excess money ready to be transferred for profile {}", excessMoneyProfileId);
            return;
        }
        ExcessMoneyTransfer excessMoneyTransfer = maybeExcessMoneyTransfer.get();
        if (excessMoneyTransfer.getExcessMoney().getTriggeredRule().getProfileCountry() == Country.SG
            && !systemOptionService.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true)) {
            log.info("Singapore hold-limit remediation is disabled; skipping excess-money transfer for profile {}", excessMoneyProfileId);
            return;
        }

        MoneyValue excessAmount = excessMoneyTransfer.getExcessMoney().getExcessAmount();
        ExcessMoneyAccountModel excessMoneyAccount = excessMoneyTransfer.getExcessMoneyAccount();
        Long recipientId = excessMoneyTransfer.getRecipientId();

        if (recipientId == null) {
            notifyMissingRecipientSlack(excessMoneyTransfer.getExcessMoney(), excessMoneyProfileId);
            return;
        }
        try {
            Long transferId = transferExcessMoney(excessMoneyProfileId, excessAmount, excessMoneyAccount, uniqueTransferId);
            if (transferId != null) {
                notifySuccessSlack(excessAmount, excessMoneyProfileId, recipientId, transferId);
                scheduleExcessMoneyTransferCheckTask(transferId, excessMoneyProfileId, depositCurrency);
            } else {
                notifySkipSlack(excessAmount, excessMoneyProfileId, recipientId);
                scheduleExcessMoneyTransferFailedTask(excessMoneyProfileId, depositCurrency);
            }
        } catch (Exception ex) {
            notifyFailureSlack(excessAmount, excessMoneyProfileId, recipientId);
            if (MAX_RETRIES.equals(processingTriesCount)) {
                scheduleExcessMoneyTransferFailedTask(excessMoneyProfileId, depositCurrency);
            }
            throw ex;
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
            "Failed to send excess money transfer of %s %s to recipient %d, profile %d",
            formatMoneyForSlack(excessMoney.getValue()),
            excessMoney.getCurrency().getCode(),
            recipientId,
            profileId);
        notificationService.notify(slackMessage);
    }

    private Long transferExcessMoney(Long profileId, MoneyValue excessMoney, ExcessMoneyAccountModel excessMoneyAccount, UUID uniqueTransferId) {
        // Retrieve the recipient
        Account recipientAccount = accountDetailsClient.getAccount(excessMoneyAccount.getRecipientId());
        if (recipientAccount == null) {
            log.warn("[EXCESS MONEY] Failed to retrieve account {} for profile {}",
                excessMoneyAccount.getRecipientId(),
                profileId);
            return null;
        }

        // Verify the ownership
        Profile profile = profileClient.getProfileById(profileId);
        if (!isExternalAccountOwnedByProfile(profile, recipientAccount)) {
            log.warn("[EXCESS MONEY] Recipient {} belongs to user {} and not user {}",
                excessMoneyAccount.getRecipientId(),
                recipientAccount.getCreatorId(),
                profile.getUserId());
            throw new OwnershipException(recipientAccount.getId(), profile);
        }

        // Find the best available balance. It can be different from the deposit balance when the users converted
        // their money and the balance of the deposit currency is too low.
        SiteCurrency recipientCurrency = SiteCurrency.findByCode(recipientAccount.getCurrency());

        // For partners, the configuration is hardcoded from a map. This is a temporary solution.
        if (profile.getCreatorClientId() != null && PARTNER_EXCESS_MONEY_TARGET_CURRENCY.get(profile.getCreatorClientId()) != null) {
            recipientCurrency = PARTNER_EXCESS_MONEY_TARGET_CURRENCY.get(profile.getCreatorClientId());
            log.info("[PARTNER EXCESS MONEY] {}: Excess money for profileId {}  with target currency {}", profile.getCreatorClientId(),
                profile.getId(), recipientCurrency);
        }

        QuoteClient.QuoteResponse bestQuote = findBestQuote(excessMoney, profile, recipientCurrency);
        if (bestQuote == null) {
            return null;
        }

        // Create the transfer
        String paymentReference = recipientAccount.getCurrency().equals("USD") ? USD_PAYMENT_REFERENCE : PAYMENT_REFERENCE;
        List<TransferAttribute> attributes = Arrays.asList(
            new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(), TransferAttributeValue.EXCESS_BALANCE_REFUND.name()),
            new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(), TransferAttributeValue.FORBIDDEN.name())
        );
        var transfer = publicTransferClient.createTransfer(
            bestQuote,
            excessMoneyAccount.getRecipientId(),
            profile.getUserId(),
            paymentReference,
            paymentReference,
            attributes,
            uniqueTransferId);

        // Make the payment
        Long transferId = transfer.getId();
        var fundingRequest = BalanceFundingRequest.builder()
            .transferId(transferId)
            .profileId(profileId)
            .payinSessionId(transfer.getPayinSessionId())
            .build();
        if (sessionBalanceFundingToggle.isEnabled(profileId)) {
            payinServiceClient.processBalancePayin(fundingRequest);
        } else {
            payinServiceClient.makePayment(fundingRequest);
        }

        // Return the transfer id
        MoneyValue source = getQuoteSource(bestQuote);
        log.info("[EXCESS MONEY] Excess money transfer {} of {} {} to recipient {} created for profile {}",
            transferId,
            source.getValue(),
            source.getCurrency(),
            excessMoneyAccount.getRecipientId(),
            profileId);
        return transferId;
    }

    private boolean isExternalAccountOwnedByProfile(Profile profile, Account recipientAccount) {
        if (BYPASS_EXCESS_MONEY_ACCOUNT_OWNERSHIP_CHECK_PARTNERS.contains(profile.getCreatorClientId())) {
            return true;
        }

        if (recipientAccount.getCreatorId().equals(profile.getUserId())) {
            return true;
        }

        if (profile instanceof BusinessProfile businessProfile) {
            List<AssociatedUser> associatedProfiles = profileClient.getAssociatedUsers(businessProfile.getId());
            log.info("[EXCESS MONEY] Check associated profiles {} to verify ownership for profile {} external account with creator id {}",
                associatedProfiles.stream().map(AssociatedUser::getId).collect(Collectors.toList()),
                profile.getId(),
                recipientAccount.getCreatorId());
            return associatedProfiles
                .stream()
                .anyMatch(associatedUser -> associatedUser.getId() == recipientAccount.getCreatorId());
        }

        return false;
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
            profile,
            QuoteClient.ConfigurationOverrides.builder().hasAmountLimits(false).build());
        BigDecimal quoteFee = getQuoteFee(quote);

        // Check whether we can use the balance of the deposit currency
        BalancesQuery getProfilePrimaryBalances = BalancesQuery.builder()
            .types(List.of(BalanceTypeValue.STANDARD))
            .primaryStandardOnly(true)
            .includeHidden(false)
            .build();

        List<BalanceValue> allProfileBalances = balanceClient.getProfileBalances(profile.getId(), getProfilePrimaryBalances);
        Map<SiteCurrency, MoneyValue> balanceMap = allProfileBalances.stream().filter(balanceValue -> List.of("NOT_INVESTED", "UNKNOWN").contains(balanceValue.getInvestmentState())).collect(Collectors.toMap(
                BalanceValue::getCurrency, BalanceValue::getAmount));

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
                log.warn("[EXCESS MONEY] Failed to retrieve rate", e);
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
                profile,
                QuoteClient.ConfigurationOverrides.builder().hasAmountLimits(false).build());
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
            profile,
            QuoteClient.ConfigurationOverrides.builder().hasAmountLimits(false).build());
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

    private void scheduleExcessMoneyTransferCheckTask(Long transferId, Long excessMoneyProfileId, SiteCurrency depositCurrency) {
        log.info("[ExcessMoneyTransferPipeline] Scheduling EXCESS_MONEY_TRANSFER_CHECK task 1 day from now for transferId {}, profileId {}", transferId, excessMoneyProfileId);

        ExcessMoneyTransferCheckEvent data = new ExcessMoneyTransferCheckEvent(transferId, excessMoneyProfileId, depositCurrency);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(UUID.randomUUID())
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name())
            .setRunAfterTime(ZonedDateTime.now(ClockHolder.getClock()).plus(Duration.ofDays(1))));
    }

    private void scheduleExcessMoneyTransferFailedTask(Long excessMoneyProfileId, SiteCurrency depositCurrency) {
        log.info("[ExcessMoneyTransferPipeline] Scheduling EXCESS_MONEY_TRANSFER_FAILED task for profileId {}", excessMoneyProfileId);

        ExcessMoneyTransferFailedEvent data = new ExcessMoneyTransferFailedEvent(excessMoneyProfileId, depositCurrency);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(UUID.randomUUID())
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()));
    }
}
