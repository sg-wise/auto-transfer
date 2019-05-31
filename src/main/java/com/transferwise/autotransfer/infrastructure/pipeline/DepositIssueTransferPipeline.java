package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.BalanceWithBankDetailsValue;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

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
        log.info("[DEPO NO ORDER] processing message: " + event.toString());

        Profile profile = profileClient.getProfileById(event.getSenderProfileId());
        SiteCurrency sourceCurrency = SiteCurrency.valueOf(event.getCurrency());
        SiteCurrency targetCurrency = SiteCurrency.valueOf(event.getCurrency());
        Optional<AccountResponse> account = balanceClient.getAccountsByProfileId(profile.getId()).stream().filter(AccountResponse::isActive).findFirst();
        log.info("[DEPO NO ORDER] account found: {}", account.isPresent());
        if (account.isPresent()) {
            Optional<BalanceWithBankDetailsValue> targetBalance = account.get().getBalances().stream().filter(x -> x.getCurrency().equals(targetCurrency)).findFirst();

            String availableCcys = account.get().getBalances().stream()
                    .map(BalanceWithBankDetailsValue::getCurrency).map(Objects::toString)
                    .collect(Collectors.joining(", ", "[", "]"));

            log.info("[DEPO NO ORDER] available ccys: {} - targetBalance: {}", availableCcys, targetBalance.isPresent());
            if (targetBalance.isPresent()) {
                log.info("[DEPO NO ORDER] targetBalance visible: {}", targetBalance.get().isVisible());
            }

            if (targetBalance.isPresent() && targetBalance.get().isVisible()) {
                QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuote(sourceCurrency, targetCurrency, BigDecimal.valueOf(event.getAmount()), profile);
                Long createdTransferId = transferClient.createTransfer(createTransferCommand(quoteResponse.getId(), account.get().getRecipientId(), profile.getUserId()), eventId);
                notifyOnSlack(profile.getUserId(), profile.getId(), account.get().getRecipientId(),
                        quoteResponse.getId(), event.getBankTransactionId(), createdTransferId, event.getAmount(), sourceCurrency, targetCurrency);
            }
        }
        log.info("[DEPO NO ORDER] message processed: " + event.toString());
    }

    private void notifyOnSlack(long userId, long profileId, Long recipiendId, String quoteId, Long bankTransactionId, Long createdTransferId,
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
