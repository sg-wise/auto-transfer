package com.transferwise.autotransfer.infrastructure.pipeline;

import com.google.common.collect.ImmutableList;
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
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.BalanceValue;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.INITIATION_FLOW;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.TRANSACTION_REFUND;
import static java.util.Optional.empty;
import static java.util.Optional.of;

@Slf4j
@Component
public class DepositIssueTransferPipeline implements AutoTransferPipeline<DepositIssueFoundEvent> {

    private final static String ENABLED_REFUND_CCYS = "EUR,GBP,BGN,CHF,CZK,DKK,GEL,HRK,HUF,NOK,PLN,RON,RUB,SEK,UAH,AUD,NZD,JPY,SGD,HKD,USD,CAD,ARS,TRY";
    private final static String CCYS_WITH_SLACKLOG = "AUD,NZD,JPY,SGD,HKD,USD,CAD,ARS,TRY";

    private final static String ACTOR = "auto-transfer";
    private final static String RECIPIENT_NAME = "Transferwise";
    private final static String TOPUP_REFERENCE = "AutoCredit";
    private final static String REFUND_REFERENCE = "AutoRefund";
    private final static String BALANCE_TOPUP_REMARK = "Deposit no order - topup";
    private final static String REFUND_TRANSFER_REMARK = "Deposit no order - refund";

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
    AsyncLinkingClient asyncLinkingClient;

    @Autowired
    NotificationClient notificationClient;

    @Override
    public void process(DepositIssueFoundEvent event, UUID eventId) {
        log.info("[DEPO NO ORDER] processing message: {}", event.toString());

        Profile profile = profileClient.getProfileById(event.getSenderProfileId());
        SiteCurrency currency = SiteCurrency.valueOf(event.getCurrency());
        BigDecimal amount = BigDecimal.valueOf(event.getAmount());

        Long balanceRecipientId = getBalanceRecipientIfAvailable(profile, currency).orElse(null);

/*        if (balanceRecipientId != null) {
            long createdTransferId = createTransferWithQoute(profile, currency, amount, balanceRecipientId, eventId, true);
            slackNotification(profile.getUserId(), profile.getId(), event.getBankTransactionId(), createdTransferId, currency, event.getIdentifiedBy(), true);
            notificationClient.sendNotification("admin-depo-no-order-balance", createdTransferId, profile.getId());
            triggerLinkCreateEvent(event, createdTransferId, true);
        } else if (ENABLED_REFUND_CCYS.contains(event.getCurrency())) {
            log.info("[DEPO NO ORDER] Refund transfer will be created for deposit {} and profile {}", event.getBankTransactionId(), event.getSenderProfileId());
            long createdTransferId = createTransferWithQoute(profile, currency, amount, getOrCreateEmptyRecipient(profile, currency).getId(), eventId, false);
            slackNotification(profile.getUserId(), profile.getId(), event.getBankTransactionId(), createdTransferId, currency, event.getIdentifiedBy(), false);
            triggerRefundByCancellingTransfer(createdTransferId);
            notificationClient.sendNotification("admin-no-payment-refund", createdTransferId, profile.getId());
            triggerLinkCreateEvent(event, createdTransferId, false);
        } else {
            matchNotify(profile.getUserId(), profile.getId(), event.getBankTransactionId(), currency, event.getIdentifiedBy(), false);
        }
*/

        // DRY run only for k8s testing:
        if (balanceRecipientId != null) {
            matchNotify(profile.getUserId(), profile.getId(), event.getBankTransactionId(), currency, event.getIdentifiedBy(), true);
        } else {
            matchNotify(profile.getUserId(), profile.getId(), event.getBankTransactionId(), currency, event.getIdentifiedBy(), false);
        }

        /*getBalanceRecipientIfAvailable(profile.getId(), currency).ifPresentOrElse(balanceRecipientId -> {
                    long createdTransferId = createTransferWithQoute(profile, currency, amount, balanceRecipientId, eventId, true);
                    slackNotification(profile.getUserId(), profile.getId(), event.getBankTransactionId(), createdTransferId, currency, event.getIdentifiedBy(), true);
                    notificationClient.sendNotification("admin-depo-no-order-balance", createdTransferId, profile.getId());
                },
                () -> {
                    long createdTransferId = createTransferWithQoute(profile, currency, amount, getOrCreateEmptyRecipient(profile).getId(), eventId, false);
                    slackNotification(profile.getUserId(), profile.getId(), event.getBankTransactionId(), createdTransferId, currency, event.getIdentifiedBy(), false);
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

    private void triggerLinkCreateEvent(DepositIssueFoundEvent event, long transferId, boolean isBalanceTopup) {
        String remark = isBalanceTopup ? BALANCE_TOPUP_REMARK : REFUND_TRANSFER_REMARK;
        asyncLinkingClient.publishCreateLinkEvent(transferId, event.getBankTransactionId(), event.getAmount(), remark);
    }

    private Optional<Long> getBalanceRecipientIfAvailable(Profile profile, SiteCurrency currency) {
        Optional<AccountResponse> borderlessAccount = balanceClient.getActiveAccount(profile.getId());
        log.info("[DEPO NO ORDER] borderless account exists: {}", borderlessAccount.isPresent());
        if (borderlessAccount.isPresent() && borderlessAccount.get().isActive()) {
            AccountResponse account = borderlessAccount.get();
            Optional<SiteCurrency> targetBalance = account.getBalances().stream()
                    .filter(BalanceValue::isVisible)
                    .map(BalanceValue::getCurrency)
                    .filter(currency::equals).findFirst();

            boolean isActive = targetBalance.isPresent();

            log.info("[DEPO NO ORDER] target balance: {}, isActive: {}", targetBalance.orElse(null), isActive);

            return isActive ? of(account.getRecipientId()) : empty();
        } else {
            return empty();
        }
    }

    private Account getOrCreateEmptyRecipient(Profile profile, SiteCurrency currency) {
        Account recipient = new Account();
        Name name = new Name();
        name.setFullName(RECIPIENT_NAME + " " + currency.getCode());
        recipient.setType(AccountDetailsType.Empty.name());
        recipient.setName(name);
        recipient.setProfileId(profile.getId());
        recipient.setCreatorId(profile.getUserId());
        recipient.setLegalEntityType(LegalEntityType.INSTITUTION);
        recipient.setCountry("gb");
        recipient.setCurrency(currency.getCode());
        recipient.setActive(true);
        log.info("[DEPO NO ORDER] Creating recipient: {}", recipient);
        return accountDetailsClient.createAccount(recipient);
    }

    private void matchNotify(long userId, long profileId, Long bankTransactionId, SiteCurrency sourceCurrency,
                             SenderIdentificationMethod identifiedBy, boolean balanceTopup) {
        String slackMessage = String.format("*[Depo no order]* based on _%s_\n" +
                        "*From %s*\n" +
                        (balanceTopup ? "Balance top-up" : "Refund transfer") + " match successfully found for %s\n" +
                        "Profile %d\n" +
                        "Deposit %s",
                identifiedBy.name(),
                sourceCurrency,
                NotificationService.getPrefString(userId),
                profileId,
                NotificationService.getFriendlyBankTransactionString(bankTransactionId));
        notificationService.notify(slackMessage);
    }

    private void slackNotification(long userId, long profileId, Long bankTransactionId, Long createdTransferId,
                                SiteCurrency sourceCurrency, SenderIdentificationMethod identifiedBy, boolean balanceTopup) {
        if (!CCYS_WITH_SLACKLOG.contains(sourceCurrency.getCode())) {
            return;
        }
        String slackMessage = String.format("*[Depo no order]* From *%s* based on _%s_\n" +
                        (balanceTopup ? "Balance top-up" : "Refund transfer") + " successfully created for User %s " +
                        "Profile %d " +
                        "Deposit %s " +
                        "Transfer %s\n",
                sourceCurrency,
                identifiedBy.name(),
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
        if (!balanceTopup) {
            transferCreationCommand.setTransferAttributes(
                    ImmutableList.of(new TransferAttribute(INITIATION_FLOW.name(), TRANSACTION_REFUND.name()))
            );
        }
        return transferCreationCommand;
    }

    private TransferMetadata getTransferMetadata() {
        TransferMetadata transferMetadata = new TransferMetadata();
        transferMetadata.setClientId(ACTOR);
        return transferMetadata;
    }

}
