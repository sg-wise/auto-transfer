package com.transferwise.autotransfer.holdlimit;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteResponse;
import com.transferwise.autotransfer.model.Transfer;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationResult;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitTransferQuoteService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.TransactionStateValue;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
    private static final Set<String> COMPLETED_RESERVATION_TRANSFER_FLOWS = Set.of(
        TransferAttributeValue.EXCESS_BALANCE_REFUND.name(),
        TransferAttributeValue.OPS_TRANSFER.name()
    );

    private final AccountDetailsClient accountDetailsClient;
    private final HoldLimitTransferQuoteService holdLimitTransferQuoteService;
    private final ProfileService profileService;
    private final PublicTransferClient publicTransferClient;
    private final PayinServiceClient payinServiceClient;
    private final TransferClient transferClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;

    public Optional<HoldLimitTransferFromBalanceReservationResult> execute(
        Long profileId,
        Long recipientId,
        Long balanceReservationId,
        UUID idempotenceId
    ) {
        WithdrawalResponse response = balanceClient.getBalanceReservation(balanceReservationId);
        if (response == null) {
            throw new IllegalStateException("Balance reservation not found for balanceReservationId: " + balanceReservationId);
        }
        if (!TransactionStateValue.PENDING.name().equals(response.getState())) {
            log.info("[HoldLimitCreateTransferFromBalanceReservation] Skipping reservation {} in state {} for profileId {}",
                balanceReservationId, response.getState(), profileId);
            return completedTransfer(response, profileId);
        }
        if (response.getAmount() == null) {
            throw new IllegalStateException("Balance reservation amount not found for balanceReservationId: " + balanceReservationId);
        }
        Transfer transfer = setupTransfer(
            profileId,
            recipientId,
            response.getAmount().getValue(),
            response.getAmount().getCurrency(),
            idempotenceId
        );
        log.info("[HoldLimitCreateTransferFromBalanceReservation] Created transfer: {} for profileId: {}", transfer.getId(), profileId);
        String transferPayinSessionId = transfer.getPayinSessionId();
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
        return Optional.of(new HoldLimitTransferFromBalanceReservationResult(transfer.getId()));
    }

    private Optional<HoldLimitTransferFromBalanceReservationResult> completedTransfer(WithdrawalResponse response, Long profileId) {
        if (!TransactionStateValue.COMPLETED.name().equals(response.getState()) || !"TRANSFER".equals(response.getChannelName())) {
            return Optional.empty();
        }
        long transferId;
        try {
            transferId = Long.parseLong(response.getChannelReferenceId());
        } catch (NumberFormatException e) {
            log.warn("[HoldLimitCreateTransferFromBalanceReservation] Invalid transfer reference for reservation {}", response.getId());
            return Optional.empty();
        }
        if (transferId <= 0) {
            return Optional.empty();
        }
        var transfer = transferClient.findById(transferId);
        if (transfer.isEmpty() || profileId == null || !profileId.equals(transfer.get().getProfileId())) {
            log.warn("[HoldLimitCreateTransferFromBalanceReservation] Transfer {} not found or does not belong to profile {} for reservation {}",
                transferId, profileId, response.getId());
            return Optional.empty();
        }
        if (transfer.get().getAttributes() == null || transfer.get().getAttributes().stream()
            .noneMatch(attribute -> TransferAttributeType.INITIATION_FLOW.name().equals(attribute.getType())
                && attribute.getValue() != null
                && COMPLETED_RESERVATION_TRANSFER_FLOWS.contains(attribute.getValue()))) {
            log.warn("[HoldLimitCreateTransferFromBalanceReservation] Transfer {} has no supported initiation flow for reservation {}",
                transferId, response.getId());
            return Optional.empty();
        }
        return Optional.of(new HoldLimitTransferFromBalanceReservationResult(transferId));
    }

    private Transfer setupTransfer(Long profileId, Long recipientId, BigDecimal sourceAmount, SiteCurrency sourceCurrency, UUID idempotenceId) {
        Account recipientAccount = accountDetailsClient.getAccount(recipientId);
        if (recipientAccount == null) {
            throw new IllegalStateException("Recipient account not found for recipientId: " + recipientId);
        }
        Profile profile = profileService.getProfileById(profileId);
        SiteCurrency recipientCurrency = SiteCurrency.findByCode(recipientAccount.getCurrency());
        QuoteResponse quote = holdLimitTransferQuoteService.getQuote(sourceAmount, sourceCurrency, recipientCurrency, profile);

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
            idempotenceId).getId();

        return transferClient.findForFunding(transferId).orElseThrow(
            () -> new IllegalStateException("Transfer with transferId: " + transferId + " not found during lookup"));
    }

    private void payingWithBalanceReservation(Long profileId, String payinSessionId, Long balanceReservationId) {
        ReservedBalancePayinRequest request = new ReservedBalancePayinRequest(payinSessionId, balanceReservationId);
        payinServiceClient.processReservedBalancePayin(profileId, request);
    }
}
