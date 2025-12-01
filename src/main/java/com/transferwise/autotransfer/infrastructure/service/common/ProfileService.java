package com.transferwise.autotransfer.infrastructure.service.common;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProfileService {

    @Qualifier("non-cached")
    private final ProfileClient profileClient;

    public Profile getProfileById(Long profileId) {
        return profileClient.getProfileById(profileId);
    }

    public List<Profile> getDuplicatesForProfile(Long profileId) {
        // profile-service should not return the profile of the given ProfileId, but filtering-it out just to be safe
        return profileClient.getDuplicatesForProfile(profileId)
                .stream().filter(profile -> !profile.getId().equals(profileId)).toList();
    }
}
