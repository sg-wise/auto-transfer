package com.transferwise.autotransfer.client.identity;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.web.util.UriComponentsBuilder.fromPath;

@Slf4j
@Service
public class RestIdentityClient implements IdentityClient {

	private final RestTemplate restTemplate;

	public RestIdentityClient(@Qualifier("identityRestTemplate") RestTemplate identityRestTemplate) {
		this.restTemplate = identityRestTemplate;
	}

	@Override
	public Long getUserIdByEmail(String email) {
		log.info("[Identity] Get user id by email");
		String url = fromPath("/api/v1/users/search").queryParam("email", email).toUriString();
		Map userDto = restTemplate.exchange(url, GET, null, Map.class).getBody();
		log.info("reply: {}", userDto);
		return (Long) userDto.get("userId");
	}

}
