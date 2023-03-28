package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

import java.util.List;

@RequiredArgsConstructor
public class CachedRestProfileClient implements ProfileClient {

	private final ProfileClient profileClient;

	@Cacheable("profile")
	public Profile getProfileById(Long id) {
		return profileClient.getProfileById(id);
	}

    @Override
    public List<Profile> getDuplicatesForProfile(Long profileId) {
        return profileClient.getDuplicatesForProfile(profileId);
    }
}
