package com.transferwise.autotransfer.client.identity;

import com.google.common.collect.ImmutableMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.http.HttpMethod.POST;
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
		String url = fromPath("/api/v1/users/search").toUriString();
		HttpEntity<Map<String,String>> entity = new HttpEntity<>(ImmutableMap.of("email", email));
		return Long.parseLong(restTemplate.exchange(url, POST, entity,
				new ParameterizedTypeReference<HashMap<String, Object>>(){}).getBody().get("userId").toString());
	}

}
