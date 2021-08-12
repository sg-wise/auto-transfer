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
		return newQuote(sourceCurrency, targetCurrency, amount, profile, ConfigurationOverrides.noOverrides());
	}

	@Override
	public QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile, ConfigurationOverrides quoteConfigurationOverrides) {
		return newQuoteWithRecipient(sourceCurrency, targetCurrency, amount, profile, null, null, quoteConfigurationOverrides);
	}

	@Override
	public QuoteResponse newQuoteWithRecipient(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile, Long recipientId, QuoteType type, ConfigurationOverrides quoteConfigurationOverrides) {
		try {
			QuoteRequest.QuoteRequestBuilder requestBuilder = QuoteRequest.builder()
					.profile(profile.getId())
					.user(profile.getUserId())
					.sourceCurrency(sourceCurrency.getCode())
					.targetCurrency(targetCurrency.getCode())
					.sourceAmount(amount)
					.amountLimits(quoteConfigurationOverrides.isHasAmountLimits());
			if (recipientId != null) {
				requestBuilder.targetAccount(recipientId);
			}
			if (type != null) {
				requestBuilder.type(type);
			}
			QuoteRequest quoteRequest = requestBuilder.build();
			log.info("QuoteRequest: {}", quoteRequest);
			return restTemplate.postForObject("/internal/v2/quotes/", quoteRequest, QuoteResponse.class);
		} catch (Exception e) {
			throw new QuoteClientException(e);
		}
	}
}
