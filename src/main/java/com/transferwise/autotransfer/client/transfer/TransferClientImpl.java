package com.transferwise.autotransfer.client.transfer;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.feign.RetryableOauthErrors;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.transfer.api.command.CreateTransferCommand;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@Slf4j
@Component
public class TransferClientImpl implements TransferClient {

	@Autowired
	FeignTransferClient client;


	@RetryableOauthErrors
	public Long createTransfer(DepositEvent depositEvent, Recipient recipient, SiteCurrency targetCurrency, Long userId) {

		TransferDto transferDto = client.create(UUID.randomUUID(), createTransferCommand(depositEvent, recipient, targetCurrency, userId));
		return transferDto.getId();
	}

	private CreateTransferCommand createTransferCommand(DepositEvent event, Recipient recipient,
	                                                    SiteCurrency targetCurrency, Long userId) {
		// Check if there is a pending transfer with which we can reuse

		String transferPurpose = recipient.getReceiverType() == Recipient.ReceiverType.PRIVATE ?
				"PC02" : "PC10";

		return CreateTransferCommand.builder()
				.feeAmount(0D)
				.invoiceValue(event.getAmount().getValue().doubleValue())
				.sourceValue(event.getAmount().getValue().doubleValue())
				.sourceCurrency(event.getAmount().getCurrency().getCode())
				.targetCurrency(targetCurrency.getCode())
				.fixTypeTarget(false)
				.profileId(event.getProfileId())
				.userId(userId)
				.targetRecipientId(recipient.getId())
				.paymentReference("Automatic transfer")
				.paymentPurpose(transferPurpose)
				.attributes(defaultAttributes())
				.build();
	}

	private List<TransferAttributeDto> defaultAttributes() {
		TransferAttributeDto dto = TransferAttributeDto.builder()
				.type(TransferAttributeType.TRANSFER_TYPE.name())
				.value(TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
				.build();
		return Arrays.asList(dto);
	}
}
