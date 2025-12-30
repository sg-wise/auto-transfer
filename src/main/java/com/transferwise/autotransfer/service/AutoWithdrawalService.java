package com.transferwise.autotransfer.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.api.AutoWithdrawal;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClientException;
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyUtil;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.payin.interfaces.attempt.ResponseStatus;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AutoWithdrawalService {
    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final PublicTransferClient publicTransferClient;
    private final QuoteClient quoteClient;
    private final PayinServiceClient restPayinServiceClient;

    private static final Set<TransferAttribute> TRANSFER_ATTRIBUTES =
        Set.of(new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(),
            TransferAttributeValue.FORBIDDEN.name()));

    public String autoInrWithdrawal(Long profileId, AutoWithdrawal request) {
        log.info("Starting processing for auto withdrawal for profile: {} and ticket: {}", profileId, request.getJiraTicketId());
        var profile = profileClient.getProfileById(profileId);
        if (profile == null || profile.getAddress() == null || !Country.IN.countryISO3code().equals(profile.getAddress().getCountryIso3Code())) {
            log.info("Invalid profile ID: {} provided in request which may not be based in India", profileId);
            throw new IllegalArgumentException("invalid profile provided for conversion");
        }

        var amountToDeduct = new MoneyValue(request.getBalanceAmount(), request.getBalanceCurrency());
        var quote = createQuote(amountToDeduct, request.getPayoutCurrency(), profile, request.getRecipientId());

        PublicTransferDto transfer;
        try {
            transfer = createTransferFromQuote(quote, profile.getUserId(), request.getRecipientId(), request.getIdempotenceId());
        } catch (Exception e) {
            log.info("Error while creating transfer for profileId={}, recipientId={}, error={}", profileId, request.getRecipientId(), e.getMessage());
            if (e instanceof TransferClientException && WebClientResponseException.class.isAssignableFrom(e.getCause().getClass())) {
                // checking if the 422 response is due to fraudulent recipient
                log.info("Error WebClientResponse body: {}", ((WebClientResponseException) e.getCause()).getResponseBodyAsString());
            }
            throw e;
        }

        log.info("Transfer with id: {} created to handle card withdrawal for profile:{} and user:{}", transfer.getId(), profileId, transfer.getUser());

        payForTransferUsingBalance(transfer.getId());

        log.info("Successfully funded transfer with id: {} for profile: {}", transfer.getId(), profileId);

        return "Done";
    }

    private QuoteClient.QuoteResponse createQuote(MoneyValue depositAmount, SiteCurrency payoutCurrency, Profile profile, Long payoutRecipientId) {
        return quoteClient.newQuoteWithRecipient(depositAmount.getCurrency(), payoutCurrency, depositAmount.getValue(), profile, payoutRecipientId, null, QuoteClient.ConfigurationOverrides.noOverrides());
    }

    private PublicTransferDto createTransferFromQuote(QuoteClient.QuoteResponse quote, Long userId, Long recipientId, UUID idempotenceId) {
        return publicTransferClient.createTransfer(constructTransferCreationCommand(quote, userId, recipientId), idempotenceId);
    }

    private TransferCreationCommand constructTransferCreationCommand(QuoteClient.QuoteResponse quote, Long userId, Long recipientId) {

        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference(ReceiveOnlyUtil.sanitizePaymentReference("CARDWITHDRAWAL"));
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setQuoteUuid(quote.getId());
        transferCreationCommand.setUserId(userId);
        transferCreationCommand.setTransferAttributes(new ArrayList<>(TRANSFER_ATTRIBUTES));

        TransferMetadata transferMetadata = new TransferMetadata();
        transferMetadata.setClientId("auto-transfer");

        transferCreationCommand.setTransferMetadata(transferMetadata);

        return transferCreationCommand;
    }

    private void payForTransferUsingBalance(Long transferId) {
        var result = restPayinServiceClient.makePayment(transferId);
        log.info("Payment attempt result for transfer:{} is {} {}",
            transferId,
            result.map(PaymentAttemptResponse::getStatus).orElse(null),
            result.map(PaymentAttemptResponse::getErrorCode).orElse("")
        );
        Preconditions.checkArgument(
            result.filter(r -> r.getStatus() != ResponseStatus.REJECTED).isPresent(),
            "Pay-in rejected for transfer");
    }
}
