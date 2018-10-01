package com.transferwise.autotransfer.client.payin;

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
			PaymentAttemptResponse paymentAttemptResponse = restTemplate.postForObject("/v1/transfers/5/attempts",
					req,
					PaymentAttemptResponse.class,
					String.valueOf(transferId));
			return Optional.ofNullable(paymentAttemptResponse);
		} catch (Exception e) {
			throw new PayinClientException(e);
		}
	}

}
