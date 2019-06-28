package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.account.interfaces.v2.LegalEntityType;
import com.transferwise.account.interfaces.v2.Name;
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.depositAccount.DepositAccountClient;
import com.transferwise.autotransfer.client.notification.NotificationClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.BalanceValue;
import com.transferwise.deposit.api.vo.DepositAccount;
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
import java.util.*;

import static java.util.Optional.empty;
import static java.util.Optional.of;

@Slf4j
@Component
public class DepositIssueTransferPipeline implements AutoTransferPipeline<DepositIssueFoundEvent> {

    private final static String ACTOR = "auto-transfer";
    private final static String RECIPIENT_NAME = "Transferwise";
    private final static String TOPUP_REFERENCE = "AutoCredit";
    private final static String REFUND_REFERENCE = "AutoRefund";

    @Autowired
    @Qualifier("non-cached")
    BalanceClient balanceClient;

    @Autowired
    @Qualifier("cached")
    ProfileClient profileClient;

    @Autowired
    AccountDetailsClient accountDetailsClient;

    @Autowired
    QuoteClient quoteClient;

    @Autowired
    NotificationService notificationService;

    @Autowired
    TransferClient transferClient;

    @Autowired
    DepositAccountClient depositAccountClient;

    @Autowired
    AsyncTransferClient asyncTransferClient;

    @Autowired
    NotificationClient notificationClient;

    @Override
    public void process(DepositIssueFoundEvent event, UUID eventId) {
        log.info("[DEPO NO ORDER] processing message: {}", event.toString());

        Profile profile = profileClient.getProfileById(event.getSenderProfileId());
        SiteCurrency currency = SiteCurrency.valueOf(event.getCurrency());
        BigDecimal amount = BigDecimal.valueOf(event.getAmount());

        Long balanceRecipientId = getBalanceRecipientIfAvailable(profile.getId(), currency).orElse(null);
        boolean balanceTopup = balanceRecipientId != null;

        //*** LOG ONLY
		//  matchNotify(profile.getUserId(), profile.getId(), event.getBankTransactionId(), currency, balanceTopup);
		//***

        Long targetRecipientId;
        if (balanceRecipientId != null) {
            targetRecipientId = balanceRecipientId;
        } else {
            targetRecipientId = getOrCreateEmptyRecipient(profile).getId();
        }

        long createdTransferId = createTransferWithQoute(profile, currency, amount, targetRecipientId, eventId, balanceTopup);
        slackNotification(profile.getUserId(), profile.getId(), event.getBankTransactionId(), createdTransferId, currency, balanceTopup);

        String notificationId;
        if (!balanceTopup) {
            notificationId = "admin-no-payment-refund";
            triggerRefundByCancellingTransfer(createdTransferId);
        } else {
            notificationId = "admin-depo-no-order-balance";
        }
        notificationClient.sendNotification(notificationId, createdTransferId, profile.getId());

        /*getBalanceRecipientIfAvailable(profile.getId(), currency).ifPresentOrElse(balanceRecipientId -> {
                    long createdTransferId = createTransferWithQoute(profile, currency, amount, balanceRecipientId, eventId, true);
                    slackNotification(profile.getUserId(), profile.getId(), event.getBankTransactionId(), createdTransferId, currency, true);
                    notificationClient.sendNotification("admin-depo-no-order-balance", createdTransferId, profile.getId());
                },
                () -> {
                    long createdTransferId = createTransferWithQoute(profile, currency, amount, getOrCreateEmptyRecipient().getId(), eventId, false);
                    slackNotification(profile.getUserId(), profile.getId(), event.getBankTransactionId(), createdTransferId, currency, false);
                    triggerRefundByCancellingTransfer(createdTransferId);
                    notificationClient.sendNotification("admin-no-payment-refund", createdTransferId, profile.getId());
                }
        );*/

        log.info("[DEPO NO ORDER] message processed: {}", event.toString());
    }

    private long createTransferWithQoute(Profile profile, SiteCurrency currency, BigDecimal amount, Long recipientId, UUID eventId, boolean balanceTopup) {
        QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuote(currency, currency, amount, profile);
        log.info("[DEPO NO ORDER] Quote id: {}", quoteResponse.getId());
        return transferClient.createTransfer(createTransferCommand(quoteResponse.getId(), recipientId, profile.getUserId(), balanceTopup), eventId);
    }

    private void triggerRefundByCancellingTransfer(Long transferId) {
        asyncTransferClient.publishCancelInitiatedEvent(transferId, ACTOR);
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

            boolean isActive = targetBalance.isPresent();// && isBorderlessAccountActive(profileId, targetBalance.orElse(null));

            try {
                isBorderlessAccountActive(profileId, targetBalance.orElse(null));
            } catch (Exception e) {
                log.error("Error ignored", e);
            }

            log.info("[DEPO NO ORDER] target balance: {}, isActive: {}", targetBalance.orElse(null), isActive);

            return isActive ? of(account.getRecipientId()) : empty();
        } else {
            return empty();
        }
    }

    private boolean isBorderlessAccountActive(Long profileId, SiteCurrency targetBalance) {
        if (targetBalance == null) {
            return false;
        }
        List<DepositAccount> accounts = depositAccountClient.getBalanceDepositAccounts(profileId);
        if (accounts != null) {
            return accounts.stream().anyMatch(a -> a.getActive() && a.getBank().getCurrency().equals(targetBalance));
        }
        return false;
    }

    private Account getOrCreateEmptyRecipient(Profile profile) {
        Account recipient = new Account();
        Name name = new Name();
        name.setFullName(RECIPIENT_NAME);
        recipient.setType(AccountDetailsType.Empty.name());
        recipient.setName(name);
        recipient.setProfileId(profile.getId());
        recipient.setCreatorId(profile.getUserId());
        recipient.setLegalEntityType(LegalEntityType.INSTITUTION);
        recipient.setCountry("gb");
        recipient.setCurrency("GBP");
        log.info("[DEPO NO ORDER] Creating recipient: {}", recipient);
        return accountDetailsClient.createAccount(recipient);
    }

    private void matchNotify(long userId, long profileId, Long bankTransactionId, SiteCurrency sourceCurrency, boolean balanceTopup) {
        String slackMessage = String.format("*[Depo no order]*\n" +
                        "*From %s*\n" +
                        (balanceTopup ? "Balance top-up" : "Refund transfer") + " match successfully found for %s\n" +
                        "Profile %d\n" +
                        "Deposit %s",
                sourceCurrency,
                NotificationService.getPrefString(userId),
                profileId,
                NotificationService.getFriendlyBankTransactionString(bankTransactionId));
        notificationService.notify(slackMessage);
    }

    private void slackNotification(long userId, long profileId, Long bankTransactionId, Long createdTransferId,
                                SiteCurrency sourceCurrency, boolean balanceTopup) {
        String slackMessage = String.format("*[Depo no order]*\n" +
                        "*From %s*\n" +
                        (balanceTopup ? "Balance top-up" : "Refund transfer") + " successfully created for User %s\n" +
                        "Profile %d\n" +
                        "Deposit %s\n" +
                        "Transfer %s\n",
                sourceCurrency,
                NotificationService.getPrefString(userId),
                profileId,
                NotificationService.getFriendlyBankTransactionString(bankTransactionId),
                NotificationService.getFriendlyTransferString(createdTransferId));
        notificationService.notify(slackMessage);
    }

    private TransferCreationCommand createTransferCommand(String quoteId, Long recipientId, Long userId, boolean balanceTopup) {
        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference(balanceTopup ? TOPUP_REFERENCE : REFUND_REFERENCE);
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setTransferMetadata(getTransferMetadata());
        transferCreationCommand.setQuoteUuid(quoteId);
        transferCreationCommand.setUserId(userId);
        return transferCreationCommand;
    }

    private TransferMetadata getTransferMetadata() {
        TransferMetadata transferMetadata = new TransferMetadata();
        transferMetadata.setClientId(ACTOR);
        return transferMetadata;
    }

}
