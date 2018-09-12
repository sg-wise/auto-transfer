package com.transferwise.autotransfer.client.transfer;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.feign.RetryableOauthErrors;
import com.transferwise.transfer.api.command.CreateTransferCommand;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.UUID;

@AllArgsConstructor
@Slf4j
@Component
public class TransferClientImpl implements TransferClient {

	@Autowired
	FeignTransferClient client;


	@RetryableOauthErrors
	public UUID createTransfer(DepositEvent depositEvent, Long defaultecipientId) {

		// Generate UUID here to create transfer
		UUID transferId = UUID.randomUUID();
		TransferDto transferDto = client.create(transferId, createTransferCommand(depositEvent, defaultecipientId));
		return transferId;
	}

	private CreateTransferCommand createTransferCommand(DepositEvent event, Long defaultecipientId) {

		return CreateTransferCommand.builder()
				.feeAmount(0D) // TODO: Find out about this fee - probably not needed for balance
				.invoiceValue(event.getAmount().getValue().doubleValue())
				.sourceValue(event.getAmount().getValue().doubleValue())
				.sourceCurrency(event.getAmount().getCurrency().getCode())
				.targetCurrency("") // TODO: Get target Currency from default recipient
				.fixTypeTarget(false)
				.profileId(event.getProfileId())
				//	.userId()
				.targetRecipientId(defaultecipientId)
			//	.paymentReference(event.getChannelReferenceId())

				.attributes(Collections.singletonList(TransferAttributeDto
						.builder()
						.type(TransferAttributeType.TRANSFER_TYPE.name())
						.value(TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
						.build()))
				.build();
	}
}
