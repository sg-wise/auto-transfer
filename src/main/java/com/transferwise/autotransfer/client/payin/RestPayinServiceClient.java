package com.transferwise.autotransfer.client.payin;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.common.domain.Country;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.payin.interfaces.attempt.AttemptType;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptRequest;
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
public class RestPayinServiceClient implements PayinServiceClient {
	private RestTemplate restTemplate;
	@Autowired
	private JsonConverter jsonConverter;

	@Autowired
	public RestPayinServiceClient(@Qualifier("payinRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Retryable(value = {Exception.class})
	public Optional<PaymentAttemptResponse> makePayment(Long transferId){
		try {
			PaymentAttemptRequest req = new PaymentAttemptRequest();
			req.setType(AttemptType.BALANCE);
			PaymentAttemptResponse paymentAttemptResponse = restTemplate.getForObject("${payin.url}/v1/transfers/{transferId}/attempts",
					PaymentAttemptResponse.class,
					String.valueOf(transferId),
					jsonConverter.fromObject(req));
			return Optional.ofNullable(paymentAttemptResponse);
		} catch (Exception e) {
			log.info("Payin Service call failed: {}", e.getMessage());
			throw e;
		}
	}

}
