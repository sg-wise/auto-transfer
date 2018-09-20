package com.transferwise.autotransfer.client.webapp;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@Component
public class RestNinjasClient implements NinjasClient {

	@Value("${transferwise.ninjas.baseUri}")
	private String ninjasBaseUri;

	private RestTemplate restTemplate;

	@Autowired
	public RestNinjasClient(@Qualifier("ninjasRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 300, multiplier = 10))
	public Long getDefaultRecipientForUser(Long userId, SiteCurrency currency){
		try {
			Long defaultRecipientId = restTemplate.getForObject("/v1/recipient/{userId}/{currency}", Long.class,
					String.valueOf(userId.longValue()), currency.getCode());
			return defaultRecipientId;
		} catch (Exception e) {
			log.info("Ninjas Service call failed: {}", e.getMessage());
			throw new NinjasClientException(e);
		}
	}
}
