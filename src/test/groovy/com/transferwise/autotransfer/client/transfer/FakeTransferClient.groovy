package com.transferwise.autotransfer.client.transfer

import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.fx.payment.SiteCurrency

class FakeTransferClient implements TransferClient {

	@Override
	Long createTransfer(DepositEvent event, Long recipientId, SiteCurrency targetCurrency, Long userId) {
		return UUID.randomUUID()
	}
}
