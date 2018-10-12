package com.transferwise.autotransfer.client.profile;


import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@Slf4j
public class CachedRestProfileClient extends RestProfileClient {

	@Autowired
	public CachedRestProfileClient(@Qualifier("profileRestTemplate") RestTemplate restTemplate) {
		super(restTemplate);
	}

	@Cacheable("profile")
	public Profile getProfileById(Long id) {
		return super.getProfileById(id);
	}
}
