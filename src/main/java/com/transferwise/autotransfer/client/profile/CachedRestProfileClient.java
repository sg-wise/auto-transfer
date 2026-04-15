package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.AssociatedUser;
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

    @Cacheable(value="user-profiles", unless = "#result.isEmpty()")
    @Override
    public List<Profile> getUserProfiles(Long userId) {
        return profileClient.getUserProfiles(userId);
    }

    @Cacheable(value="duplicate-profiles", unless = "#result.isEmpty()")
    @Override
    public List<Profile> getDuplicatesForProfile(Long profileId) {
        return profileClient.getDuplicatesForProfile(profileId);
    }

    @Cacheable(value="associated-users", unless = "#result.isEmpty()")
    @Override
    public List<AssociatedUser> getAssociatedUsers(Long profileId) {
        return profileClient.getAssociatedUsers(profileId);
    }
}
