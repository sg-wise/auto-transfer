package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.manuallinker.ManualLinkerClient;
import com.transferwise.autotransfer.model.DepositIssueParams;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DoubleApprovalService {

    private final ISystemOptionService systemOptionService;
    private final ManualLinkerClient manualLinkerClient;

    public DoubleApprovalResponse shouldRequireDoubleApproval(DoubleApprovalRequest request, boolean isBalanceTopUp) {
        if (request == null || !request.isManual()
            || (isBalanceTopUp && !systemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_TOPUP,
            false))
            || (!isBalanceTopUp && !systemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_REFUND,
            false))) {
            return DoubleApprovalResponse.builder().required(false).build();
        }

        try {
            var apiResponseOpt = manualLinkerClient.checkDoubleApproval(request.getBankTransactionId(),
                request.getLinkableObjectId(),
                request.getLinkType(),
                request.getReviewerId()).blockOptional();

            if (apiResponseOpt.isPresent()) {
                var apiResponse = apiResponseOpt.get();
                if (apiResponse.isSuccessful() && apiResponseOpt.get().getObject() != null) {
                    return apiResponse.getObject();
                } else {
                    log.info("[DOUBLE-APPROVAL] received response for double approval, successful={}, message={}.", apiResponse.isSuccessful(), apiResponse.getMessage());
                }
            }

        } catch (Exception e) {
            log.error("[DOUBLE-APPROVAL] failed to check if double approval is required for {}. Forcing double approval.", request, e);
        }

        log.info("[DOUBLE-APPROVAL] going to force double approval for {}.", request);
        return DoubleApprovalResponse.builder().required(true).remark("Forced double approval - system error").build();
    }

    public static DoubleApprovalRequest buildDoubleApprovalRequestForReceiveLink(DepositIssueParams params, Long reviewerId, Long transferId) {
        return DoubleApprovalRequest.builder()
            .isManual(params.getIdentifiedBy() == SenderIdentificationMethod.MANUAL)
            .bankTransactionId(params.getBankTransactionId())
            .linkableObjectId(transferId)
            .linkType(LegacyLinkType.RECEIVE)
            .reviewerId(reviewerId)
            .build();
    }

    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @Getter
    @ToString
    public static class DoubleApprovalRequest {
        private boolean isManual;
        private Long bankTransactionId;
        private Long linkableObjectId;
        private LegacyLinkType linkType;
        private Long reviewerId;
    }
}
