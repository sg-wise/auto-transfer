package com.transferwise.autotransfer.client.webapp;

import com.transferwise.account.interfaces.v2.Account;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

@Slf4j
@Service
public class RestWebappClient implements WebappClient {
	private static final String V1_GET_DEFAULT_RECIPIENT = "/v1/recipients/";

	@Value("${transferwise.ads.baseUri:http://account-details}")
	private String webAppBaseUri;

	private RestTemplate restTemplate;

	@Autowired
	public RestWebappClient(@Qualifier("adsRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	public Long getDefaultRecipientForProfile(Long id){
		try {
			String url = String.format("%s%s", webAppBaseUri, V1_GET_DEFAULT_RECIPIENT);
			return null;
		} catch (Exception e) {
			log.info("Webapp Service call failed: {}", e.getMessage());
			throw e;
		}
	}
}
