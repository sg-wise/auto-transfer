package com.transferwise.autotransfer.client.transfer

import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.ninjas.interfaces.Recipient
import com.transferwise.publictransfer.api.TransferCreationCommand

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.*

class FakeTransferClient implements TransferClient {

	@Override
	Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                    Long userId, UUID transferId) {
		return TEST_TRANSFER_ID_2
	}

	@Override
	Long createTransfer(
			QuoteClient.QuoteResponse quoteResponse,
			Long recipientId,
			Long userId,
			String paymentReference,
			String paymentReferenceExplanation,
			UUID transferId) {
		return TEST_TRANSFER_ID_2
	}

	@Override
	Long createTransfer(TransferCreationCommand transferCreationCommand, UUID transferId) {
		return TEST_TRANSFER_ID_11
	}
}
