package com.transferwise.autotransfer.client.transfer

import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.ninjas.interfaces.Recipient

class FakeTransferClient implements TransferClient {

	@Override
	Long createTransfer(DepositEvent event, Recipient recipient, SiteCurrency targetCurrency, Long userId) {
		return 2L
	}
}
