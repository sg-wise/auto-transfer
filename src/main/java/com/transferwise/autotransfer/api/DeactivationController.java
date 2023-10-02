package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"deactivation"})
@Slf4j
@SecurityPolicy(SouthEastAsiaDevPolicy.class)
public class DeactivationController {
    @Autowired
    private BalanceLimitService balanceLimitService;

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
