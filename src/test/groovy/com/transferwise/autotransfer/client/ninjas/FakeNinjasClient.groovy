package com.transferwise.autotransfer.client.ninjas

import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.ninjas.interfaces.Recipient

class FakeNinjasClient implements NinjasClient {

	@Override
	Recipient getDefaultRecipientForUser(Long userId, SiteCurrency currency) {
		return new Recipient().setCountryIso2Code(Country.IN.countryISO2code())
	}
}
