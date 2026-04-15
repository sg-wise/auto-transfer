package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.AssociatedUser;
import com.transferwise.profile.interfaces.Profile;

import java.util.List;

public interface ProfileClient {
	Profile getProfileById(Long profileId);

    List<Profile> getUserProfiles(Long userId);

    List<Profile> getDuplicatesForProfile(Long profileId);

    List<AssociatedUser> getAssociatedUsers(Long profileId);

}
