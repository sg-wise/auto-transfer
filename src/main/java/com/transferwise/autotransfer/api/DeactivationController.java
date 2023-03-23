package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitExceedDeactivationService;
import com.transferwise.autotransfer.infrastructure.service.ProfileNotFoundException;
import com.transferwise.autotransfer.model.Permissions;
import com.transferwise.common.domain.Country;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"deactivation"})
@Slf4j
@Secured(Permissions.ROLE_SOUTHEAST_ASIA_DEV)
public class DeactivationController {
    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;
    @Autowired
    private BalanceLimitExceedDeactivationService balanceLimitExceedDeactivationService;

    @Autowired
    private NotificationHandlerService notificationHandlerService;

    @PostMapping(path = "/{profileId}/user/deactivate", consumes = "application/json")
    public ResponseEntity<String> deactivate(@PathVariable("profileId") Long profileId, @RequestBody String countryISO2Code) {
        try {
            Country country = Country.findByIso2Code(countryISO2Code).orElse(null);

            if (country == null) {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }

            balanceLimitExceedDeactivationService.performBalanceLimitDeactivationWithUser(profileId, DeactivationReason.BALANCE_OVER_LIMIT_MANUAL, country);
            return new ResponseEntity<>(HttpStatus.OK);
        } catch (Exception exception) {
            log.error("userDeactivation failed for {}. Error message: {}", profileId, exception.getMessage());
            return new ResponseEntity<>(exception.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping(path = "/{profileId}/mca/deactivate", consumes = "application/json")
    public ResponseEntity<String> deactivate(@PathVariable("profileId") Long profileId) {
        try {
            balanceLimitExceedDeactivationService.performBalanceLimitDeactivationWithMCA(profileId);
            return new ResponseEntity<>(HttpStatus.OK);
        } catch (ProfileNotFoundException profileNotFoundException) {
            return new ResponseEntity<>(profileNotFoundException.getMessage(), HttpStatus.NOT_FOUND);
        } catch (Exception exception) {
            log.error("mcaDeactivation failed for {}. Error message: {}", profileId, exception.getMessage());
            return new ResponseEntity<>(exception.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping(path = "/{profileId}/mca/activate", consumes = "application/json")
    public ResponseEntity<String> activate(@PathVariable("profileId") Long profileId) {
        try {
            balanceLimitExceedDeactivationService.performBalanceLimitActivationWithMCA(profileId);
            return new ResponseEntity<>(HttpStatus.OK);
        } catch (ProfileNotFoundException profileNotFoundException) {
            return new ResponseEntity<>(profileNotFoundException.getMessage(), HttpStatus.NOT_FOUND);
        } catch (Exception exception) {
            log.error("mcaActivation failed for {}. Error message: {}", profileId, exception.getMessage());
            return new ResponseEntity<>(exception.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
