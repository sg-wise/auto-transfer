package com.transferwise.autotransfer.client.profile;


import com.github.benmanes.caffeine.cache.Caffeine;
import com.transferwise.profile.interfaces.Profile;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.caffeine.CaffeineCache;

class CachedRestProfileClient {

	private CaffeineCache profileOwnershipCache = new CaffeineCache("profileBelongsToUser", Caffeine.newBuilder()
			.maximumSize(10000)
			.initialCapacity(500)
			.build());


	@Cacheable("profile")
	public Profile getProfileById(Long profileId) {
		return null;
	}
}
