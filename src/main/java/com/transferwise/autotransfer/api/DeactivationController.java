package com.transferwise.autotransfer.api;

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE;

import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.AsiaGatewayPolicy;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationLogService;
import com.transferwise.autotransfer.persistence.model.MCADeactivationLog;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"deactivation"})
@Slf4j
public class DeactivationController {

    @Autowired
    private BalanceLimitService balanceLimitService;
    @Autowired
    private MCADeactivationLogService mcaDeactivationLogService;

    // DO NOT use this except for rollback of failed hold limit remediation where we want to deactivate the MCA again
    // which was activated as part of hold limit remediation.
    @PostMapping(path = "/{profileId}/mca/deactivate", consumes = "application/json")
    @SecurityPolicy(SouthEastAsiaDevPolicy.class)
    public ResponseEntity<String> deactivate(@PathVariable("profileId") Long profileId) {
        try {
            balanceLimitService.performDeactivationWithoutNotification(profileId);
            return new ResponseEntity<>(HttpStatus.OK);
        } catch (Exception e) {
            log.error("Deactivation of MCA failed for {}.", profileId, e);
            return new ResponseEntity<>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping(path = "/{profileId}/mca/activate", consumes = "application/json")
    @SecurityPolicy(SouthEastAsiaDevPolicy.class)
    public ResponseEntity<String> activate(@PathVariable("profileId") Long profileId) {
        try {
            balanceLimitService.mcaActivate(profileId);
            return new ResponseEntity<>(HttpStatus.OK);
        } catch (NullPointerException nullPointerException) {
            return new ResponseEntity<>(nullPointerException.getMessage(), HttpStatus.NOT_FOUND);
        } catch (Exception exception) {
            log.error("mcaActivation failed for {}. Error message: {}", profileId, exception.getMessage());
            return new ResponseEntity<>(exception.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping(path = "/{profileId}/mca/latest-log")
    @SecurityPolicy(anyOf = {
        @AllOf(AsiaGatewayPolicy.class),
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity<McaDeactivatedDto> isMcaDeactivatedByAutoTransfer(@PathVariable("profileId") Long profileId) {
        Optional<MCADeactivationLog> maybeMcaDeactivationLog = mcaDeactivationLogService.getLatestLog(profileId);
        if (maybeMcaDeactivationLog.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        McaDeactivatedDto responseBody = new McaDeactivatedDto(DEACTIVATE.name().equals(maybeMcaDeactivationLog.get().getActivationStatus()));
        return ResponseEntity.ok(responseBody);
    }
}
