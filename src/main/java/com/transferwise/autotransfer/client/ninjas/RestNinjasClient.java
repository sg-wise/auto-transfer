package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.ninjas.interfaces.TagDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.web.util.UriComponentsBuilder.fromPath;

@Slf4j
@Component
public class RestNinjasClient implements NinjasClient {

	private final RestTemplate restTemplate;

	@Autowired
	public RestNinjasClient(@Qualifier("ninjasRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Override
	public List<TagDto> getUserTags(long userId) {
		try {
			String url = fromPath("/v1/account/{userId}/tags").buildAndExpand(userId).toUriString();
			List<TagDto> tags = restTemplate.exchange(url, GET, null,
					new ParameterizedTypeReference<List<TagDto>>() {}).getBody();
			return tags;
		} catch (Exception e) {
			log.info("Ninjas Service call failed: {}", e.getMessage());
			throw new NinjasClientException(e);
		}
	}

}
