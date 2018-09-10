package com.transferwise.autotransfer.client.payin;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.common.domain.Country;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
public class PaymentHandler {
	private RestTemplate restTemplate;

	@Autowired
	public PaymentHandler(@Qualifier("payinRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class})
	public Optional<PaymentAttemptResponse> makePayment(UUID transferId){
		try {
			PaymentAttemptResponse paymentAttemptResponse = restTemplate.getForObject("/v1/transfers/{transferId}/attempts",
					PaymentAttemptResponse.class,
					String.valueOf(transferId));
			return Optional.ofNullable(paymentAttemptResponse);
		} catch (Exception e) {
			log.info("Account Details Service call failed: {}", e.getMessage());
			throw e;
		}
	}

}
