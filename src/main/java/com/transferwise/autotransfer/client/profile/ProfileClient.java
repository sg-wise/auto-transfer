package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.Profile;

import java.util.Optional;

public interface ProfileClient {
	Optional<Profile> getProfileById(Long profileId);
}
