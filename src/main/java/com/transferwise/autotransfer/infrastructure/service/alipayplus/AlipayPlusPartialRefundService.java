package com.transferwise.autotransfer.infrastructure.service.alipayplus;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.parameters.EmptyAccount;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.quote.QuoteClient.ConfigurationOverrides;
import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteType;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.persistence.model.AlipayPlusPartialRefund;
import com.transferwise.autotransfer.persistence.repository.AlipayPlusPartialRefundRepository;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlipayPlusPartialRefundService {

    private static final String ACTOR = "apac-partners";
    private static final String PAYMENT_REFERENCE = "AP-PREF";
    public static final String ALIPAY_PLUS_PARTIAL_REFUND_NAMESPACE = "alipay-plus-partial-refund-";

    private final PublicTransferClient publicTransferClient;
    private final QuoteClient quoteClient;
    private final AccountDetailsClient accountDetailsClient;
    private final AlipayPlusPartialRefundRepository alipayPlusPartialRefundRepository;
    @Qualifier("cached")
    private final ProfileClient profileClient;

    public AlipayPlusPartialRefundResponse createRefundTransfer(AlipayPlusPartialRefundRequest request) {
        log.info("Creating TRANSACTION_REFUND for Alipay+ partial refund: profileId={}, amount={} {}, refundRequestId={}",
            request.profileId(), request.refundAmount(), request.refundCurrency(), request.refundRequestId());

        var existingMapping = alipayPlusPartialRefundRepository.findByRefundRequestId(request.refundRequestId());
        if (existingMapping.isPresent()) {
            log.info("Refund mapping already exists for refundRequestId={}, returning existing refundTransferId={}",
                request.refundRequestId(), existingMapping.get().getRefundTransferId());
            return new AlipayPlusPartialRefundResponse(existingMapping.get().getRefundTransferId());
        }

        var refundCurrency = SiteCurrency.valueOf(request.refundCurrency());
        var profile = profileClient.getProfileById(request.profileId());
        var emptyAccount = getOrCreateEmptyRecipient(profile, refundCurrency, request);
        var quoteResponse = quoteClient.newQuoteWithRecipient(
            refundCurrency, refundCurrency, request.refundAmount(), profile, null, QuoteType.OPS, ConfigurationOverrides.noOverrides());
        log.info("Created quote {} for Alipay+ partial refund, refundRequestId={}", quoteResponse.getId(), request.refundRequestId());

        var command = createTransferCommand(quoteResponse.getId(), emptyAccount.getId(), profile.getUserId());
        var idempotenceUuid = UUID.nameUUIDFromBytes(
            (ALIPAY_PLUS_PARTIAL_REFUND_NAMESPACE + request.refundRequestId()).getBytes(StandardCharsets.UTF_8));
        var transfer = publicTransferClient.createTransfer(command, idempotenceUuid);
        log.info("Created TRANSACTION_REFUND transfer {} for Alipay+ partial refund, refundRequestId={}", transfer.getId(), request.refundRequestId());

        alipayPlusPartialRefundRepository.save(
            AlipayPlusPartialRefund.builder()
                .refundRequestId(request.refundRequestId())
                .refundTransferId(transfer.getId())
                .build());
        log.info("Persisted refund mapping: refundRequestId={} -> refundTransferId={}", request.refundRequestId(), transfer.getId());

        return new AlipayPlusPartialRefundResponse(transfer.getId());
    }

    private Account getOrCreateEmptyRecipient(Profile profile, SiteCurrency currency, AlipayPlusPartialRefundRequest request) {
        var emptyAccount = new EmptyAccount();
        emptyAccount.setUserId(profile.getUserId());
        emptyAccount.setProfileId(profile.getId());
        emptyAccount.setName(request.merchantName());
        emptyAccount.setCurrency(currency.getAlpha3Code());
        return accountDetailsClient.createEmptyAccount(emptyAccount);
    }

    private TransferCreationCommand createTransferCommand(String quoteId, Long recipientId, Long userId) {
        var command = new TransferCreationCommand();
        command.setPaymentReference(PAYMENT_REFERENCE);
        command.setRecipientId(recipientId);
        command.setTransferMetadata(getTransferMetadata());
        command.setQuoteUuid(quoteId);
        command.setUserId(userId);
        command.setTransferAttributes(
            List.of(new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(), TransferAttributeValue.TRANSACTION_REFUND.name()))
        );
        return command;
    }

    private TransferMetadata getTransferMetadata() {
        var metadata = new TransferMetadata();
        metadata.setClientId(ACTOR);
        return metadata;
    }
}
