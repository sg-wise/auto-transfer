package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

@Slf4j
@Component
public class RestProfileClient implements ProfileClient {

	private RestTemplate restTemplate;

	@Autowired
	public RestProfileClient(@Qualifier("profileRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class})
	public Optional<Profile> getProfileById(Long id){
		try {
			Profile profile = restTemplate.getForObject("/v1/profiles/{profileId}", Profile.class, String.valueOf(id.longValue()));
			return Optional.ofNullable(profile);
		} catch (Exception e) {
			log.info("Profile Service call failed: {}", e.getMessage());
			throw e;
		}
	}

}
