package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.BalanceValue;
import com.transferwise.balance.api.vo.BalanceWithBankDetailsValue;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.transfer.api.command.CreateTransferCommand;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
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
    TransferClient transferClient;

    @Autowired
    PayinServiceClient payinServiceClient;

    @Override
    public void process(DepositIssueFoundEvent event, UUID eventId) {
        log.info("processing message ... " + event.toString());

        Profile profile = profileClient.getProfileById(event.getSenderProfileId());
        SiteCurrency sourceCurrency = SiteCurrency.valueOf(event.getCurrency());
        SiteCurrency targetCurrency = SiteCurrency.valueOf(event.getCurrency());
        Optional<AccountResponse> account = balanceClient.getAccountsByProfileId(profile.getId()).stream().filter(x -> x.isActive()).findFirst();
        if(account.isPresent()){
            Optional<BalanceWithBankDetailsValue> targetBalance = account.get().getBalances().stream().filter(x -> x.getCurrency().equals(targetCurrency)).findFirst();
            if(targetBalance.isPresent() && targetBalance.get().isVisible()){
                QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuote(sourceCurrency, targetCurrency, BigDecimal.valueOf(event.getAmount()), profile);
                Long createdTransferId = transferClient.createTransfer(createTransferCommand(profile.getId(), quoteResponse.getId(), account.get().getRecipientId(), profile.getUserId(),
                        event, sourceCurrency, targetCurrency), event.getEventId());
            }
        }
    }
    private TransferCreationCommand createTransferCommand(Long profileId, String quoteId, Long recipientId, Long userId, DepositIssueFoundEvent event, SiteCurrency src, SiteCurrency target) {

        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference("auto-transfer");
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setTransferMetadata(getTransferMetadata());
        transferCreationCommand.setQuoteUuid(quoteId);
        transferCreationCommand.setUserId(userId);

        return transferCreationCommand;
    }

    private TransferMetadata getTransferMetadata() {
        String transferPurpose = TransferClient.DEFAULT_TRANSFER_PURPOSE_NO_PAYMENT_ORDER; //Is this the right purpose for transfer as this field is populated by client(auto-transfer).

        TransferMetadata transferMetadata = new TransferMetadata();
        transferMetadata.setTransferPurposes(transferPurpose);
        transferMetadata.setPaymentReferenceExplanation("Incoming balance deposit Auto Transfer");
        transferMetadata.setUserAccountPurpose(transferPurpose);
        transferMetadata.setClientId("auto-transfer");
        transferMetadata.setTransferPurposes(transferPurpose);
        return transferMetadata;
    }

}
