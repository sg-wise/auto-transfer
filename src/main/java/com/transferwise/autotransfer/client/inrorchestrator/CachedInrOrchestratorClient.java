package com.transferwise.autotransfer.client.inrorchestrator;

import com.transferwise.inrorchestrator.client.InrOrchestratorClient;
import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse;
import com.transferwise.inrorchestrator.interfaces.response.PayoutInfoResponse;
import com.transferwise.inrorchestrator.interfaces.response.VerifiedAccountResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@Qualifier("cached")
@RequiredArgsConstructor
public class CachedInrOrchestratorClient implements InrOrchestratorClientInt {

    private final InrOrchestratorClient inrOrchestratorClient;

    @Override
    @Cacheable("inr-orchestrator-verified-account")
    public Optional<VerifiedAccountResponse> getVerifiedAccountForProfile(Long profileId) {
        return inrOrchestratorClient.getVerifiedAccountForProfile(profileId).blockOptional();
    }

    @Override
    @Cacheable(value = "inr-orchestrator-payout-info", unless = "#result == null")
    public Optional<PayoutInfoResponse> getOpgspPayoutReportingInfoForTransfer(Long profileId, Long payoutTransferId, Long depositTransferId) {
        return inrOrchestratorClient.getOpgspPayoutReportingInfoForTransfer(profileId, payoutTransferId, depositTransferId).blockOptional();
    }

    @Override
    public Optional<Boolean> linkTransferToPaymentReference(Long transferId, Long depositTransferId) {
        return inrOrchestratorClient.linkTransferToPaymentReference(transferId, depositTransferId).blockOptional();
    }

    @Override
    @Cacheable(value = "inr-orchestrator-amount-limits")
    public Optional<AmountLimitResponse> getAmountLimits(String currency) {
        return inrOrchestratorClient.getAmountLimits(currency).blockOptional();
    }
}
