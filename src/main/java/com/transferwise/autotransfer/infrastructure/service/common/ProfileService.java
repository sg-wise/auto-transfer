package com.transferwise.autotransfer.infrastructure.service.common;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProfileService {

    @Qualifier("non-cached")
    private final ProfileClient profileClient;

    public Profile getProfileById(Long profileId) {
        return profileClient.getProfileById(profileId);
    }

    public List<PersonalProfile> getDuplicateProfiles(PersonalProfile profile, Country filterCountry) {
        return profileClient.getDuplicatesForProfile(profile.getId()).stream()
            .filter(p ->
                p.getAddress() != null && Objects.equals(filterCountry.countryISO3code(), p.getAddress().getCountryIso3Code()))
            .map(PersonalProfile.class::cast)
            .collect(Collectors.toList());
    }

}
