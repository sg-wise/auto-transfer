package com.transferwise.autotransfer.infrastructure.service.common;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProfileService {

    @Qualifier("non-cached")
    private final ProfileClient profileClient;

    public Profile getProfileById(Long profileId) {
        return profileClient.getProfileById(profileId);
    }
}
