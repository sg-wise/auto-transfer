package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.Profile;

public interface ProfileClient {
	Profile getProfileById(Long profileId);
	public long getUserIdForProfile(Long profileId);
}
