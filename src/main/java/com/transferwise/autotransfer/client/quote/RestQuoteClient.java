package com.transferwise.autotransfer.client.quote;

import com.transferwise.fx.payment.SiteCurrency;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.Optional;

@Slf4j
@Component
class RestQuoteClient implements QuoteClient {

	RestTemplate restTemplate;

	@Autowired
	public RestQuoteClient(@Qualifier("quoteRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Override
	public Optional<QuoteResponse> newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount) {
		try {
			QuoteRequest request = QuoteRequest.builder().sourceCurrency(sourceCurrency.getCode())
					.targetCurrency(targetCurrency.getCode())
					.sourceAmount(amount.longValueExact()).build();
			QuoteResponse quoteReponse = restTemplate.postForObject("/quote/v2/quotes", request, QuoteResponse.class);
			return Optional.of(quoteReponse);
		} catch (Exception e) {
			throw new QuoteClientException(e);
		}
	}
}
