package com.transferwise.autotransfer.client.quote


import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile

import java.time.Instant

class FakeQuoteClient implements QuoteClient {

	@Override
	QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile) {
		QuoteResponse response = new QuoteResponse()
		response.id = new Random().nextInt(1000)
		response.source = SiteCurrency.EUR
		response.target = SiteCurrency.INR
		response.sourceAmount = 10
		response.targetAmount = 801
		response.rate = 80
		response.fee = 1
		response.createdTime = Instant.now()
		return response
	}
}
