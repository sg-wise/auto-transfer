package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.model.Transfer;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.UUID;

public interface PublicTransferClient {
	String DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT = "MONEY_TO_FAMILY";
	String DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT = "P0101";
	Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient, Long userId, UUID idempotenceId);
	Transfer createTransfer(
			QuoteClient.QuoteResponse quoteResponse,
			Long recipientId,
			Long userId,
			String paymentReference,
			String paymentReferenceExplanation,
			List<TransferAttribute> attributes,
			UUID transferId);
	PublicTransferDto createTransfer(TransferCreationCommand transferCreationCommand, UUID idempotenceId);

	TransferAttributeDto createTransferAttribute(Long transferId, TransferAttributeType attributeType, TransferAttributeValue attributeValue);

	@Data
	@Builder
	class TransferPurpose {
		String code;
	//	String rationale;
	}
}
