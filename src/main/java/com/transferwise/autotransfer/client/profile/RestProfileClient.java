package com.transferwise.autotransfer.client.profile;

import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Retryable;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.HttpMethod;

@Slf4j
@Component
public class RestProfileClient implements ProfileClient {

	protected RestTemplate restTemplate;

	@Autowired
	public RestProfileClient(@Qualifier("profileRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class})
	public Profile getProfileById(Long id){
		try {
			return restTemplate.getForObject( "/v1/profiles/{profileId}",
					Profile.class, id);
		} catch (Exception e) {
			log.info("Profile Service call failed: {}", e.getMessage());
			throw new ProfileClientException(e);
		}
	}
}
