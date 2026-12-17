package com.transferwise.autotransfer.client.transfer

import com.transferwise.autotransfer.model.Transfer

import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.ninjas.interfaces.Recipient
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.publictransfer.api.TransferAttribute
import com.transferwise.publictransfer.api.TransferCreationCommand
import com.transferwise.transfer.api.entity.TransferAttributeDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.*

class FakePublicTransferClient implements PublicTransferClient {

	@Override
	Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                    Long userId, UUID transferId) {
		return TEST_TRANSFER_ID_2
	}

	@Override
	Transfer createTransfer(
			QuoteClient.QuoteResponse quoteResponse,
			Long recipientId,
			Long userId,
			String paymentReference,
			String paymentReferenceExplanation,
			List<TransferAttribute> attributes,
			UUID transferId) {
		return Transfer.builder().id(TEST_TRANSFER_ID_2).build()
	}

	@Override
	PublicTransferDto createTransfer(TransferCreationCommand transferCreationCommand, UUID transferId) {
		return PublicTransferDto.builder().id(TEST_TRANSFER_ID_11).sourceCurrency(TEST_SOURCE_CURRENCY).targetCurrency(TEST_TARGET_CURRENCY).sourceValue(TEST_SOURCE_AMOUNT).targetValue(TEST_TARGET_AMOUNT).build()
	}

	@Override
	TransferAttributeDto createTransferAttribute(Long transferId, TransferAttributeType attributeType, TransferAttributeValue attributeValue) {
		return TransferAttributeDto.builder().build() // not important for tests
	}
}
