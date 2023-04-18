package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.model.Permissions;
import com.transferwise.common.domain.Country;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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
    private BalanceLimitService balanceLimitService;

    @PostMapping(path = "/{profileId}/user/deactivate", consumes = "application/json")
    public ResponseEntity<String> deactivate(@PathVariable("profileId") Long profileId, @RequestBody String countryISO2Code) {
        try {
            Country country = Country.findByIso2Code(countryISO2Code).orElse(null);

            if (country == null) {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }

            balanceLimitService.performBalanceLimitDeactivationWithUser(profileId, DeactivationReason.BALANCE_OVER_LIMIT_MANUAL, country);
            return new ResponseEntity<>(HttpStatus.OK);
        } catch (Exception exception) {
            log.error("userDeactivation failed for {}. Error message: {}", profileId, exception.getMessage());
            return new ResponseEntity<>(exception.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping(path = "/{profileId}/mca/deactivate", consumes = "application/json")
    public ResponseEntity<String> deactivate(@PathVariable("profileId") Long profileId) {
        try {
            balanceLimitService.mcaDeactivate(profileId);
            return new ResponseEntity<>(HttpStatus.OK);
        } catch (NullPointerException nullPointerException) {
            return new ResponseEntity<>(nullPointerException.getMessage(), HttpStatus.NOT_FOUND);
        } catch (Exception exception) {
            log.error("mcaDeactivation failed for {}. Error message: {}", profileId, exception.getMessage());
            return new ResponseEntity<>(exception.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping(path = "/{profileId}/mca/activate", consumes = "application/json")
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
}
