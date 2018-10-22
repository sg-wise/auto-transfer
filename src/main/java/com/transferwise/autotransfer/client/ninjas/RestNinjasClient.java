package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Component
public class RestNinjasClient implements NinjasClient {

	private RestTemplate restTemplate;

	@Autowired
	public RestNinjasClient(@Qualifier("ninjasRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
	public Long getDefaultRecipientForUser(Long userId, SiteCurrency currency){
		try {
			Recipient defaultRecipient = restTemplate.getForObject("/v1/defaultRecipient/{userId}/{currency}", Recipient.class,
					String.valueOf(userId.longValue()), currency.getCode());
			return defaultRecipient.getId();

		} catch (Exception e) {
			log.info("Ninjas Service call failed: {}", e.getMessage());
			throw new NinjasClientException(e);
		}
	}
}
