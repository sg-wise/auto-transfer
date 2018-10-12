package com.transferwise.autotransfer.client.profile;


import com.transferwise.profile.interfaces.Profile;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.web.client.RestTemplate;

class CachedRestProfileClient extends RestProfileClient {

	public CachedRestProfileClient(RestTemplate restTemplate) {
		super(restTemplate);
	}

	@Cacheable("profile")
	public Profile getProfileById(Long id) {
		return super.getProfileById(id);
	}
}
