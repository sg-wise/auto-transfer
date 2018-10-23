package com.transferwise.autotransfer.client.transfer;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.client.RestTemplate;

@Slf4j
public class RestTransferClient {

	RestTemplate restTemplate;

//	@Autowired
	public RestTransferClient(@Qualifier("publicTransferRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}



}
