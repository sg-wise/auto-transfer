package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.ninjas.interfaces.TagDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.web.util.UriComponentsBuilder.fromPath;

@Slf4j
@Component
public class RestNinjasClient implements NinjasClient {

	private final RestTemplate restTemplate;

	@Autowired
	public RestNinjasClient(@Qualifier("ninjasRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
	public Recipient getDefaultRecipientForUser(Long userId, SiteCurrency currency){
		try {
			Recipient defaultRecipient = restTemplate.getForObject("/v1/defaultRecipient/{userId}/{currency}", Recipient.class,
					String.valueOf(userId.longValue()), currency.getCode());
			return defaultRecipient;

		} catch (Exception e) {
			log.info("Ninjas Service call failed: {}", e.getMessage());
			throw new NinjasClientException(e);
		}
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
	public Recipient getRecipient(long recipientId) {
		try {
			return restTemplate.getForObject(
					"/v1/recipients/{recipientId}",
					Recipient.class,
					String.valueOf(recipientId));
		} catch (Exception e) {
			log.info("Ninjas Service call failed: {}", e.toString());
			throw new NinjasClientException(e);
		}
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

	@Override
	public 	void addTransferTag(Long transferId, String tagName) {
		Map<String, Object> entity = Map.of("name", tagName);

		log.info("Adding the tag {} for transfer {}", tagName, transferId);
		try {
			String url = fromPath("/v1/transfer/{transferId}/tags").buildAndExpand(transferId).toUriString();
			var response = restTemplate.exchange(url, POST, new HttpEntity<>(entity), Object.class);
			log.info("Creating tag {} on transfer {} result {}", tagName, transferId, response);
		} catch (RestClientException e) {
			log.info("Ninjas Service call failed for transfer {}: {}", transferId, e.getMessage());
			throw new NinjasClientException(e);
		}
	}

}
