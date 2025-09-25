package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.manuallinker.ManualLinkerClient;
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse;
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DoubleApprovalService {

    private final ManualLinkerClient manualLinkerClient;

    public DoubleApprovalResponse shouldRequireDoubleApproval(
        boolean isManual,
        Long bankTransactionId,
        Long linkableObjectId,
        LegacyLinkType linkType,
        Actor reviewer
    ) {
        if (!isManual) {
            return DoubleApprovalResponse.builder().required(false).build();
        }

        if (!(reviewer instanceof Actor.BackofficeActor(String backofficeId, Long fxId))) {
            throw new IllegalStateException("Reviewer '%s' is not a backoffice actor despite isManual being true".formatted(reviewer));
        }

        try {
            var apiResponseOpt = manualLinkerClient.checkDoubleApproval(
                bankTransactionId,
                linkableObjectId,
                linkType,
                fxId,
                backofficeId
            ).blockOptional();

            if (apiResponseOpt.isPresent()) {
                var apiResponse = apiResponseOpt.get();
                if (apiResponse.isSuccessful() && apiResponseOpt.get().getObject() != null) {
                    return apiResponse.getObject();
                } else {
                    log.info("[DOUBLE-APPROVAL] received response for double approval, successful={}, message={}.", apiResponse.isSuccessful(), apiResponse.getMessage());
                }
            }

        } catch (Exception e) {
            log.error("[DOUBLE-APPROVAL] failed to check if double approval is required for " +
                "bankTransaction '{}', linkableObject: '{}', linkType: '{}', boId: '{}'. Forcing double approval.",
                bankTransactionId, linkableObjectId, linkType, backofficeId, e);
        }

        log.info("[DOUBLE-APPROVAL] going to force double approval for bankTransaction '{}', linkableObject: '{}', linkType: '{}', boId: '{}'",
            bankTransactionId, linkableObjectId, linkType, backofficeId);
        return DoubleApprovalResponse.builder().required(true).remark("Forced double approval - system error").build();
    }
}
