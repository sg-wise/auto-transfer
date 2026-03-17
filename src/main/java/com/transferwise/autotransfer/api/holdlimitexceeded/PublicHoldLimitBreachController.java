package com.transferwise.autotransfer.api.holdlimitexceeded;

import com.transferwise.apiauthorization.core.authorization.AuthorizationService;
import com.transferwise.apiauthorization.core.clientdetails.ApiClientDetails;
import com.transferwise.autotransfer.config.security.policy.publicapi.DefaultPublicApiSecurityPolicy;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.persistence.repository.HoldLimitBreachRepository;
import com.transferwise.domainauthorization.interfaces.Permission;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
