package com.transferwise.autotransfer.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@Slf4j
public class PaymentHandler {
	private RestTemplate restTemplate;

	@Autowired
	public PaymentHandler(@Qualifier("payinRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

}
