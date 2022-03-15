package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

@RequiredArgsConstructor
public class CachedRestProfileClient implements ProfileClient {

	private final ProfileClient profileClient;

	@Cacheable("profile")
	public Profile getProfileById(Long id) {
		return profileClient.getProfileById(id);
	}
}
