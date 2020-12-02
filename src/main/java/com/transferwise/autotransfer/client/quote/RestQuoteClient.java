package com.transferwise.autotransfer.client.quote;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

@Slf4j
@Component
class RestQuoteClient implements QuoteClient {

	RestTemplate restTemplate;

	@Autowired
	public RestQuoteClient(@Qualifier("quoteRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@Override
	public QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile) {
		try {
			QuoteRequest request = QuoteRequest.builder().sourceCurrency(sourceCurrency.getCode())
					.targetCurrency(targetCurrency.getCode())
					.sourceAmount(amount)
					.user(profile.getUserId())
					.profile(profile.getId())
					.build();

			QuoteResponse quoteReponse = restTemplate.postForObject("/quote/v2/quotes/", request, QuoteResponse.class);
			return quoteReponse;
		} catch (Exception e) {
			 throw new QuoteClientException(e);
		}
	}

	@Override
	public QuoteResponse newBalanceQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile, Long recipientId) {
		try {
			QuoteRequest request = QuoteRequest.builder()
					.profile(profile.getId())
					.user(profile.getUserId())
					.targetAccountId(recipientId)
					.sourceCurrency(sourceCurrency.getCode())
					.targetCurrency(targetCurrency.getCode())
					.sourceAmount(amount)
					.build();
			return restTemplate.postForObject("/quote/v2/quotes/", request, QuoteResponse.class);
		} catch (Exception e) {
			throw new QuoteClientException(e);
		}
	}
}
