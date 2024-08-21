package com.transferwise.autotransfer.client.inrorchestrator;

import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse;
import com.transferwise.inrorchestrator.interfaces.response.PayoutInfoResponse;
import com.transferwise.inrorchestrator.interfaces.response.VerifiedAccountResponse;

import java.util.Optional;

public interface InrOrchestratorClientInt {
    Optional<VerifiedAccountResponse> getVerifiedAccountForProfile(Long profileId);

    Optional<PayoutInfoResponse> getOpgspPayoutReportingInfoForTransfer(Long profileId, Long payoutTransferId, Long depositTransferId);

    Optional<Boolean> linkTransferToPaymentReference(Long transferId, Long depositTransferId);

    Optional<AmountLimitResponse> getAmountLimits(String currency);
}
