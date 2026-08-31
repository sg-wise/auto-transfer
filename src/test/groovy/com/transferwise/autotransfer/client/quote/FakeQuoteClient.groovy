package com.transferwise.autotransfer.client.quote

import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile

import java.time.Instant

class FakeQuoteClient implements QuoteClient {

	@Override
	QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile) {
		return defaultResponse(sourceCurrency, targetCurrency, amount)
	}

	@Override
	QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile, ConfigurationOverrides quoteConfigurationOverrides) {
		return defaultResponse(sourceCurrency, targetCurrency, amount)
	}

	@Override
	QuoteResponse newQuoteWithRecipient(
			SiteCurrency sourceCurrency,
			SiteCurrency targetCurrency,
			BigDecimal amount,
			Profile profile,
			Long recipientId,
			QuoteType type,
			ConfigurationOverrides quoteConfigurationOverrides
	) {
		return defaultResponse(sourceCurrency, targetCurrency, amount)
	}

    @Override
    QuoteResponse newQuoteForConversion(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal sourceAmount, Long profileId,
        Long userId, QuoteType type, ConfigurationOverrides quoteConfigurationOverrides) {
        return defaultResponse(sourceCurrency, targetCurrency, sourceAmount)
    }

    @Override
    QuoteResponse newQuoteWithTargetAmount(
            SiteCurrency sourceCurrency,
            SiteCurrency targetCurrency,
            BigDecimal targetAmount,
            Profile profile,
            Long recipientId,
            QuoteType type,
            ConfigurationOverrides quoteConfigurationOverrides
    ) {
        return defaultResponse(sourceCurrency, targetCurrency, targetAmount)
    }


	def defaultResponse(
			SiteCurrency sourceCurrency,
			SiteCurrency targetCurrency,
			BigDecimal amount
	) {
		QuoteResponse response = new QuoteResponse()
		response.id = new Random().nextInt(1000)
		response.rate = 80
		response.createdTime = Instant.now()
		response.paymentOptions = new ArrayList<>();
		response.paymentOptions.add(new PaymentOptionResponse(
				sourceCurrency: sourceCurrency,
				targetCurrency: targetCurrency,
				sourceAmount: amount,
				targetAmount: amount * 80,
				fee: new FeeResponse(1),
				payIn: 'BANK_TRANSFER'
		))
		return response
	}
}
