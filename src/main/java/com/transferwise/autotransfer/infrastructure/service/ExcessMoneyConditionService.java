package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ExcessMoneyConditionService {
    private final ProfileClient profileClient;

    private static final String SINGAPORE_ISO3CODE = "SGP";

    public ExcessMoneyConditionService(@Qualifier("cached") ProfileClient profileClient) {
        this.profileClient = profileClient;
    }

    public boolean isSingaporeProfile(Long profileId) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            return profile != null && profile.getAddress() != null
                    && SINGAPORE_ISO3CODE.equalsIgnoreCase(profile.getAddress().getCountryIso3Code());
        } catch (Exception exception) {
            log.warn("Failed to retrieve profile id " + profileId + ": " + exception.toString());
            return false;
        }
    }
}
