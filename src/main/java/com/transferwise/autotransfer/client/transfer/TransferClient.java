package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

public interface TransferClient {
	String DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT = "MONEY_TO_FAMILY";
	String DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT = "P0101";
	Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                    Long userId, UUID transferId);
	Long createTransfer(
			QuoteClient.QuoteResponse quoteResponse,
			Long recipientId,
			Long userId,
			String paymentReference,
			String paymentReferenceExplanation,
			UUID transferId);
	Long createTransfer(TransferCreationCommand transferCreationCommand, UUID transferId);

	@Data
	@Builder
	class TransferPurpose {
		String code;
	//	String rationale;
	}
}
