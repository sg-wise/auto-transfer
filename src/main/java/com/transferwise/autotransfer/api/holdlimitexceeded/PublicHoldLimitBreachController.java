package com.transferwise.autotransfer.api.holdlimitexceeded;

import com.transferwise.apiauthorization.core.authorization.AuthorizationService;
import com.transferwise.apiauthorization.core.clientdetails.ApiClientDetails;
import com.transferwise.autotransfer.config.security.policy.publicapi.DefaultPublicApiSecurityPolicy;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CompleteHoldLimitRemediation;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.persistence.repository.HoldLimitBreachRepository;
import com.transferwise.domainauthorization.interfaces.Permission;
import com.wise.api.contracts.errors.codes.access.DefaultAccessErrorCode;
import com.wise.api.contracts.errors.codes.validation.DefaultValidationErrorCode;
import com.wise.api.contracts.errors.exceptions.AccessErrorResponseException;
import com.wise.api.contracts.errors.exceptions.ValidationErrorResponseException;
import com.wise.api.contracts.errors.responses.ValidationProblemDetail;
import com.wise.common.security.annotations.SecurityPolicy;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


import java.util.List;

@RestController
@RequestMapping(path = "/v1/profiles/{profileId}/balances/hold-limit-breach")
@Slf4j
@RequiredArgsConstructor
public class PublicHoldLimitBreachController {

    private final AuthorizationService authorizationService;
    private final HoldLimitBreachRepository holdLimitBreachRepository;
    private final PublicHoldLimitBreachTransformer transformer;
    private final CompleteHoldLimitRemediation completeHoldLimitRemediation;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;

    @SecurityPolicy(DefaultPublicApiSecurityPolicy.class)
    @GetMapping
    public ResponseEntity<List<PublicHoldLimitBreach>> getHoldLimitBreaches(
        @PathVariable Long profileId,
        @RequestParam(required = false) PublicHoldLimitBreachState state,
        @RequestParam(name = "closing_reason", required = false) PublicHoldLimitBreachClosingReason closingReason,
        ApiClientDetails apiClientDetails
    ) {
        authorizationService.authorizeForProfileScopedResource(
            apiClientDetails,
            profileId,
            Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS
        );

        log.info("[PublicHoldLimitBreachController] Fetching hold limit breaches for profileId: {}, state: {}, closingReason: {}",
            profileId, state, closingReason);

        List<HoldLimitBreach> launchpadTasks = holdLimitBreachRepository.findHoldLimitBreachByProfileIdAndFilters(
            profileId,
            state == PublicHoldLimitBreachState.CLOSED,
            state == PublicHoldLimitBreachState.OPEN,
            toInternalClosingReason(closingReason)
        );

        List<PublicHoldLimitBreach> holdLimitBreaches = launchpadTasks.stream()
            .map(task -> transformer.toPresentation(new HoldLimitBreachTransformCommand(task)))
            .toList();

        log.info("[PublicHoldLimitBreachController] Found {} hold limit breaches for profileId: {}", holdLimitBreaches.size(), profileId);

        return ResponseEntity.ok(holdLimitBreaches);
    }

    @SecurityPolicy(DefaultPublicApiSecurityPolicy.class)
    @PostMapping(path = "/{holdLimitBreachId}", consumes = "application/json")
    public ResponseEntity<Void> closeHoldLimitBreach(
        @PathVariable Long profileId,
        @PathVariable Long holdLimitBreachId,
        @Valid @RequestBody CloseHoldLimitBreachRequest request,
        ApiClientDetails apiClientDetails
    ) {
        authorizationService.authorizeForProfileScopedResource(
            apiClientDetails,
            profileId,
            Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS
        );

        if (request.state() != PublicHoldLimitBreachState.CLOSED) {
            throw new ValidationErrorResponseException(
                ValidationProblemDetail.forStatusWithError(HttpStatus.BAD_REQUEST, DefaultValidationErrorCode.INVALID_VALUE, "Only state CLOSED is supported", "state"));
        }

        HoldLimitBreach holdLimitBreach = holdLimitBreachRecordService.getHoldLimitBreachById(holdLimitBreachId);
        if (holdLimitBreach == null) {
            throw new ValidationErrorResponseException(
                ValidationProblemDetail.forStatusWithError(HttpStatus.NOT_FOUND, DefaultValidationErrorCode.NOT_FOUND, "Hold limit breach not found: " + holdLimitBreachId, "holdLimitBreachId"));
        }
        if (!holdLimitBreach.getProfileId().equals(profileId)) {
            throw new AccessErrorResponseException(HttpStatus.FORBIDDEN, DefaultAccessErrorCode.FORBIDDEN,
                "Hold limit breach " + holdLimitBreachId + " does not belong to profile " + profileId);
        }

        if (holdLimitBreach.getClosedAt() != null) {
            throw new ValidationErrorResponseException(ValidationProblemDetail.forStatusWithError(HttpStatus.BAD_REQUEST, DefaultValidationErrorCode.INVALID_VALUE,
                "Hold limit breach " + holdLimitBreachId + " is already closed", "holdLimitBreachId"));
        }

        log.info("[PublicHoldLimitBreachController] Closing hold limit breach {} for profileId: {} with recipientId: {}",
            holdLimitBreachId, profileId, request.targetRecipientId());

        completeHoldLimitRemediation.execute(CompleteHoldLimitRemediationCommand.builder()
            .method(HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
            .launchpadTaskId(holdLimitBreachId)
            .recipientId(request.targetRecipientId())
            .profileId(profileId)
            .build());

        return ResponseEntity.noContent().build();
    }

    private HoldLimitBreachClosingReason toInternalClosingReason(PublicHoldLimitBreachClosingReason closingReason) {
        if (closingReason == null) {
            return null;
        }
        return switch (closingReason) {
            case AUTOMATICALLY_RESOLVED -> HoldLimitBreachClosingReason.RESERVATION_RELEASED;
            case MANUALLY_RESOLVED -> HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT;
        };
    }
}
