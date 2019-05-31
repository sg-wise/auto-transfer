package com.transferwise.autotransfer.client.transfer

import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.ninjas.interfaces.Recipient
import com.transferwise.publictransfer.api.TransferCreationCommand

class FakeTransferClient implements TransferClient {

	@Override
	Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                    Long userId, UUID trasnferId) {
		return 2L
	}

	@Override
	Long createTransfer(TransferCreationCommand transferCreationCommand, UUID transferId) {
		return 11L
	}
}
