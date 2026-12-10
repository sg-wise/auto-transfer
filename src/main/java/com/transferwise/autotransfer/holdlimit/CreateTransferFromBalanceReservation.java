package com.transferwise.autotransfer.holdlimit;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.quote.QuoteClient.ConfigurationOverrides;
import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteResponse;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationResult;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.ExternalReferenceDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Slf4j
@Component("holdLimitCreateTransferFromBalanceReservation")
@RequiredArgsConstructor
public class CreateTransferFromBalanceReservation {

    private static final String PAYMENT_REFERENCE = "Excess money";
    private static final String USD_PAYMENT_REFERENCE = "TW";
    private static final String PAYIN_SESSION_ID_KEY = "PAYIN_SESSION_ID";

    private final AccountDetailsClient accountDetailsClient;
    private final QuoteClient quoteClient;
    private final ProfileService profileService;
    private final PublicTransferClient publicTransferClient;
    private final PayinServiceClient payinServiceClient;
    private final TransferClient transferClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;

    public HoldLimitTransferFromBalanceReservationResult execute(Long profileId, Long recipientId, Long balanceReservationId, UUID idempotenceId) {
        WithdrawalResponse response = balanceClient.getBalanceReservation(balanceReservationId);
        if (response == null || response.getAmount() == null) {
            throw new IllegalStateException("Balance reservation amount not found for balanceReservationId: " + balanceReservationId);
        }
        TransferDto transfer = setupTransfer(
            profileId,
            recipientId,
            response.getAmount().getValue(),
            response.getAmount().getCurrency(),
            idempotenceId
        );
        log.info("[HoldLimitCreateTransferFromBalanceReservation] Created transfer: {} for profileId: {}", transfer.getId(), profileId);
        String transferPayinSessionId = getPayinSessionId(transfer);
        if (transferPayinSessionId == null) {
            throw new IllegalStateException("Payin session ID not found for transferId: " + transfer.getId());
        }
        log.info(
            "[HoldLimitCreateTransferFromBalanceReservation] Processing Payin to transfer {}, sessionId {}, profileId {}, balanceReservation {}",
            transfer.getId(),
            transferPayinSessionId,
            profileId,
            balanceReservationId
        );
        payingWithBalanceReservation(profileId, transferPayinSessionId, balanceReservationId);
        return new HoldLimitTransferFromBalanceReservationResult(transfer.getId());
    }

    private TransferDto setupTransfer(Long profileId, Long recipientId, BigDecimal sourceAmount, SiteCurrency sourceCurrency, UUID idempotenceId) {
        Account recipientAccount = accountDetailsClient.getAccount(recipientId);
        if (recipientAccount == null) {
            throw new IllegalStateException("Recipient account not found for recipientId: " + recipientId);
        }
        Profile profile = profileService.getProfileById(profileId);
        SiteCurrency recipientCurrency = SiteCurrency.findByCode(recipientAccount.getCurrency());
        QuoteResponse quote = getQuote(sourceAmount, sourceCurrency, recipientCurrency, profile,
            ConfigurationOverrides.builder().hasAmountLimits(false).payInMethod(QuoteClient.BALANCE_PAYIN_METHOD).build());

        String paymentReference = recipientCurrency.equals(SiteCurrency.USD) ? USD_PAYMENT_REFERENCE : PAYMENT_REFERENCE;
        List<TransferAttribute> attributes = Arrays.asList(
            new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(), TransferAttributeValue.EXCESS_BALANCE_REFUND.name()),
            new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(), TransferAttributeValue.FORBIDDEN.name())
        );

        Long transferId = publicTransferClient.createTransfer(
            quote,
            recipientId,
            profile.getUserId(),
            paymentReference,
            paymentReference,
            attributes,
            idempotenceId);

        return transferClient.findById(transferId).orElseThrow(
            () -> new IllegalStateException("Transfer with transferId: " + transferId + " not found during lookup"));
    }

    private QuoteResponse getQuote(BigDecimal sourceAmount, SiteCurrency sourceCurrency, SiteCurrency recipientCurrency, Profile profile,
                                   ConfigurationOverrides configurationOverrides) {
        return quoteClient.newQuote(sourceCurrency, recipientCurrency, sourceAmount, profile, configurationOverrides);
    }

    private void payingWithBalanceReservation(Long profileId, String payinSessionId, Long balanceReservationId) {
        ReservedBalancePayinRequest request = new ReservedBalancePayinRequest(payinSessionId, balanceReservationId);
        payinServiceClient.processReservedBalancePayin(profileId, request);
    }

    private String getPayinSessionId(TransferDto transfer) {
        if (transfer == null || transfer.getExternalReferences() == null) {
            return null;
        }

        return transfer.getExternalReferences().stream()
            .filter(er -> PAYIN_SESSION_ID_KEY.equals(er.getType()))
            .findFirst()
            .map(ExternalReferenceDto::getValue)
            .orElse(null);
    }
}
