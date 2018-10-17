package com.transferwise.autotransfer.client.ninjas

import com.transferwise.fx.payment.SiteCurrency

class FakeNinjasClient implements NinjasClient {

	@Override
	Long getDefaultRecipientForUser(Long userId, SiteCurrency currency) {
		return UUID.randomUUID()
	}
}
