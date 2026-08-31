package com.transferwise.autotransfer.api.indiainpersonkyc;

import com.transferwise.autotransfer.config.security.policy.backoffice.SouthAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.InrOrchestratorPolicy;
import com.transferwise.autotransfer.infrastructure.service.indiainpersonkyc.IndiaInPersonKycDeferredTopupSetupService;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller for setting up deferred top-up auto-transfers as part of the India in-person KYC flow.
 *
 * <p>Called by {@code inr-orchestrator} during the in-person KYC orchestration. This API creates
 * a TW task and returns {@code 200 OK} — the actual transfer setup happens asynchronously in the
 * task processor.
 *
 * <h3>Idempotency</h3>
 * <p>The {@code endToEndId} in the request is used as the TW task ID. Repeated calls with the
 * same {@code endToEndId} are safe and will return {@code 200 OK} without creating duplicate tasks.
 *
 * <h3>Access</h3>
 * <p>Accessible by {@code inr-orchestrator} (service-to-service) and South Asia developers
 * (backoffice).
 */
@RestController
@RequestMapping(path = {"/v1/india-in-person-kyc"})
@RequiredArgsConstructor
public class IndiaInPersonKycDeferredTopupSetupController {

    private final IndiaInPersonKycDeferredTopupSetupService deferredTopupSetupService;

    @SecurityPolicy(anyOf = {
        @AllOf(InrOrchestratorPolicy.class),
        @AllOf(SouthAsiaDevPolicy.class)
    })
    @PostMapping(path = "/deferred-topup-setup")
    public ResponseEntity<Void> setupDeferredTopup(@Valid @RequestBody IndiaInPersonKycDeferredTopupSetupRequest request) {
        deferredTopupSetupService.createTask(request);
        return ResponseEntity.ok().build();
    }
}
