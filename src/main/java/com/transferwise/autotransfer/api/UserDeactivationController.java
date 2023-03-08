package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.UserDeactivationService;
import com.transferwise.autotransfer.model.Permissions;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"user-deactivation"})
@Slf4j
@Secured(Permissions.ROLE_SOUTHEAST_ASIA_DEV)
public class UserDeactivationController {
    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;
    @Autowired
    private UserDeactivationService userDeactivationService;
    @Autowired
    private NotificationHandlerService notificationHandlerService;

    @PostMapping(path = "/{profileId}/deactivate", consumes = "application/json")
    public HttpStatus deactivate(@PathVariable("profileId") Long profileId, @RequestBody String countryISO2Code) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            Country country = Country.findByIso2Code(countryISO2Code).orElse(null);

            if (profile == null || country == null) {
                return HttpStatus.NOT_FOUND;
            }

            CreateMessageCommand command = notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, country);
            userDeactivationService.deactivateAndNotify(profile, DeactivationReason.BALANCE_OVER_LIMIT_MANUAL, command);

            return HttpStatus.OK;
        } catch (Exception exception) {
            log.error("userDeactivation failed for {}. Error message: {}", profileId, exception.getMessage());
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
    }

}
