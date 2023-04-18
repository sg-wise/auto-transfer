package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.usersecurity.UserSecurityClient;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.security.v1.model.DeactivationReason;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@AllArgsConstructor
public class UserDeactivationService {
    @Qualifier("cached")
    private ProfileClient profileClient;
    private final UserSecurityClient userSecurityClient;

    public void deactivate(Long profileId, DeactivationReason deactivationReason) {
        Profile profile = profileClient.getProfileById(profileId);
        Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
        userSecurityClient.addDeactivation(profile.getUserId(), deactivationReason);
    }
}
