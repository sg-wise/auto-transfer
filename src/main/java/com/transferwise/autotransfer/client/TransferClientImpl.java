package com.transferwise.autotransfer.client;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.feign.RetryableOauthErrors;
import com.transferwise.transfer.api.command.CreateTransferCommand;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.UUID;

@Service
class TransferClientImpl implements TransferClient {

	FeignTransferClient client;

	public TransferClientImpl(FeignTransferClient client) {
		this.client = client;
	}


	@RetryableOauthErrors
	public UUID createTransfer(DepositEvent depositEvent) {

		// Generate UUID here to create transfer
		UUID transferId = UUID.randomUUID();
		TransferDto transferDto = client.create(transferId, createTransferCommand(depositEvent));
		return transferId;
	}

	private CreateTransferCommand createTransferCommand(DepositEvent event) {

		return CreateTransferCommand.builder()
				.feeAmount(0D) // TODO: Find out about this fee - probably not needed for balance
				.invoiceValue(event.getAmount().getValue().doubleValue())
				.sourceValue(event.getAmount().getValue().doubleValue())
				.sourceCurrency(event.getAmount().getCurrency().getCode())
				.targetCurrency("") // default recipient currency TODO: or recipient address country
				.fixTypeTarget(false)
				.profileId(event.getProfileId())
				//	.userId()
				.targetRecipientId(0L) // default recipient id TODO
				//	.paymentReference()

				.attributes(Collections.singletonList(TransferAttributeDto
						.builder()
						.type(TransferAttributeType.TRANSFER_TYPE.name())
						.value(TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
						.build()))
				.build();
	}
}
