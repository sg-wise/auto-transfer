package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.BalanceValue;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static java.util.Optional.empty;
import static java.util.Optional.of;

@Slf4j
@Component
public class DepositIssueTransferPipeline implements AutoTransferPipeline<DepositIssueFoundEvent> {

    @Autowired
    @Qualifier("non-cached")
    BalanceClient balanceClient;

    @Autowired
    @Qualifier("cached")
    ProfileClient profileClient;

    @Autowired
    QuoteClient quoteClient;

    @Autowired
    NotificationService notificationService;

    @Autowired
    TransferClient transferClient;

    @Override
    public void process(DepositIssueFoundEvent event, UUID eventId) {
        log.info("[DEPO NO ORDER] processing message: {}", event.toString());

        Profile profile = profileClient.getProfileById(event.getSenderProfileId());
        SiteCurrency currency = SiteCurrency.valueOf(event.getCurrency());

        log.info("[DEPO NO ORDER] {}", profile);

        getBalanceRecipientIfAvailable(profile.getId(), currency).ifPresent(balanceRecipientId ->
            matchNotify(profile.getUserId(), profile.getId(), event.getBankTransactionId(), currency)
        );

        //getBalanceRecipientIfAvailable(profile.getId(), currency).ifPresent(balanceRecipientId -> {
        //    QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuote(currency, currency, BigDecimal.valueOf(event.getAmount()), profile);
        //    Long createdTransferId = transferClient.createTransfer(createTransferCommand(quoteResponse.getId(), balanceRecipientId, profile.getUserId()), eventId);
        //    transferNotify(profile.getUserId(), profile.getId(), balanceRecipientId,
        //            quoteResponse.getId(), event.getBankTransactionId(), createdTransferId, event.getAmount(), currency, currency);
        //});

        log.info("[DEPO NO ORDER] message processed: {}", event.toString());
    }

    private Optional<Long> getBalanceRecipientIfAvailable(Long profileId, SiteCurrency currency) {
        Optional<AccountResponse> borderlessAccount = balanceClient.getActiveAccount(profileId);

        log.info("[DEPO NO ORDER] borderless account exists: {}", borderlessAccount.isPresent());
        if (borderlessAccount.isPresent()) {
            AccountResponse account = borderlessAccount.get();
            Optional<SiteCurrency> targetBalance = account.getBalances().stream()
                    .filter(BalanceValue::isVisible)
                    .map(BalanceValue::getCurrency)
                    .filter(currency::equals).findFirst();

            String availableCcys = account.getBalances().stream()
                    .filter(BalanceValue::isVisible)
                    .map(BalanceValue::getCurrency).map(Objects::toString)
                    .collect(Collectors.joining(", ", "[", "]"));

            log.info("[DEPO NO ORDER] available balances: {} - target balance: {}", availableCcys, targetBalance.orElse(null));

            return targetBalance.isPresent() ? of(account.getRecipientId()) : empty();
        } else {
            return empty();
        }
    }

    private void matchNotify(long userId, long profileId, Long bankTransactionId, SiteCurrency sourceCurrency) {
        String slackMessage = String.format("*[Depo no order]*\n" +
                        "*From %s*\n" +
                        "Balance top-up match successfully found for %s\n" +
                        "Profile %d\n" +
                        "Deposit %s",
                sourceCurrency,
                NotificationService.getPrefString(userId),
                profileId,
                NotificationService.getFriendlyBankTransactionString(bankTransactionId));
        notificationService.notify(slackMessage);
    }

    private void transferNotify(long userId, long profileId, Long recipiendId, String quoteId, Long bankTransactionId, Long createdTransferId,
                               Double amount, SiteCurrency sourceCurrency, SiteCurrency targetCurrency) {
        String slackMessage = String.format("Balance top-up successfully created for User %s\n" +
                        "Profile %d\n" +
                        "Recipient %d\n" +
                        "Quote %s\n" +
                        "Deposit %s\n" +
                        "Transfer %s\n" +
                        "Amount %s From-%s - To-%s",
                NotificationService.getFriendlyUserString(userId),
                profileId,
                recipiendId,
                quoteId,
                NotificationService.getFriendlyBankTransactionString(bankTransactionId),
                NotificationService.getFriendlyTransferString(createdTransferId),
                amount,
                sourceCurrency,
                targetCurrency);
        notificationService.notify(slackMessage);
    }

    private TransferCreationCommand createTransferCommand(String quoteId, Long recipientId, Long userId) {
        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference("AutoCredit");
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setTransferMetadata(getTransferMetadata());
        transferCreationCommand.setQuoteUuid(quoteId);
        transferCreationCommand.setUserId(userId);
        return transferCreationCommand;
    }

    private TransferMetadata getTransferMetadata() {
        TransferMetadata transferMetadata = new TransferMetadata();
        transferMetadata.setClientId("auto-transfer");
        return transferMetadata;
    }

}
