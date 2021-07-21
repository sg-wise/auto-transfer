package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.config.security.ClientErrorException;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Component
public class RestTransferClient implements TransferClient {

	@Autowired
	FeignTransferClient feignTransferClient;

	@Autowired
	JsonConverter jsonConverter;

	public RestTransferClient(FeignTransferClient feignTransferClient, JsonConverter jsonConverter) {
		this.feignTransferClient = feignTransferClient;
		this.jsonConverter = jsonConverter;
	}

	@Override
	public Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                           Long userId, UUID transferId) {
		try {
			TransferCreationCommand transferCreationCommand = createTransferCommand(quoteResponse, recipient, userId);
			PublicTransferDto transferDto = feignTransferClient.createTransfer(transferId, transferCreationCommand);
			return transferDto.getId();
		} catch (Exception e) {
			log.error(e.getLocalizedMessage());
			throw new TransferClientException(e);
		}
	}

	@Override
	public Long createTransfer(
			QuoteClient.QuoteResponse quoteResponse,
			Long recipientId,
			Long userId,
			String paymentReference,
			String paymentReferenceExplanation,
			List<TransferAttribute> attributes,
			UUID transferId) {
		try {
			TransferCreationCommand transferCreationCommand = createTransferCommand(
					quoteResponse,
					recipientId,
					userId,
					paymentReference,
					paymentReferenceExplanation,
					attributes);
			PublicTransferDto transferDto = feignTransferClient.createTransfer(transferId, transferCreationCommand);
			return transferDto.getId();
		} catch (Exception e) {
			log.error(e.getLocalizedMessage());
			throw new TransferClientException(e);
		}
	}

	@Override
	public Long createTransfer(TransferCreationCommand transferCreationCommand, UUID transferId) {
		try {
			PublicTransferDto transferDto = feignTransferClient.createTransfer(transferId, transferCreationCommand);
			return transferDto.getId();
		} catch (ClientErrorException ce) {
			String errorMessage = extractErrorMessageFromBody(ce.getBody());
			log.info("Transfer creation failed, payload: {}", errorMessage);
			throw new TransferClientException(errorMessage);
		} catch (Exception e) {
			log.error(e.getLocalizedMessage());
			throw new TransferClientException(e);
		}
	}

	@Override
	public TransferAttributeDto createTransferAttribute(@NonNull Long transferId, @NonNull TransferAttributeType attributeType, @NonNull TransferAttributeValue attributeValue) {
		try {
			TransferAttributeDto attribute =
				TransferAttributeDto.builder()
					.transferId(transferId)
					.type(attributeType.name())
					.value(attributeValue.name())
					.active(true)
					.build();
			return feignTransferClient.createTransferAttribute(transferId, attribute);
		} catch (ClientErrorException ce) {
			String errorMessage = extractErrorMessageFromBody(ce.getBody());
			log.info("Transfer attribute creation failed, payload: {}", errorMessage);
			throw new TransferClientException(errorMessage);
		} catch (Exception e) {
			log.error(e.getLocalizedMessage());
			throw new TransferClientException(e);
		}
	}

	private TransferCreationCommand createTransferCommand(
			QuoteClient.QuoteResponse quoteResponse,
			Recipient recipient,
			Long userId) {
		// TODO: Check if there is a pending transfer which we can reuse

		TransferCreationCommand transferCreationCommand = createTransferCommand(
				quoteResponse,
				recipient.getId(),
				userId,
				"auto-transfer",
				"",
				Collections.emptyList());
		transferCreationCommand.setTransferMetadata(getTransferMetadata(recipient));
		return transferCreationCommand;
	}

	private TransferCreationCommand createTransferCommand(
			QuoteClient.QuoteResponse quoteResponse,
			Long recipientId,
			Long userId,
			String paymentReference,
			String paymentReferenceExplanation,
			List<TransferAttribute> attributes) {
		TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
		transferCreationCommand.setPaymentReference(paymentReference);
		transferCreationCommand.setRecipientId(recipientId);
		transferCreationCommand.setQuoteUuid(quoteResponse.getId());
		transferCreationCommand.setUserId(userId);
		transferCreationCommand.setTransferAttributes(attributes);
		transferCreationCommand.setTransferMetadata(getTransferMetadata(paymentReferenceExplanation));

		return transferCreationCommand;
	}


	private TransferMetadata getTransferMetadata(Recipient recipient) {
		String transferPurpose = recipient.getReceiverType() == Recipient.ReceiverType.PRIVATE ?
				DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT : DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT;

		TransferMetadata transferMetadata = getTransferMetadata("Incoming balance deposit Auto Transfer");
		transferMetadata.setUserAccountPurpose(transferPurpose);
		transferMetadata.setClientId("auto-transfer");
		transferMetadata.setTransferPurposes(buildTransferPurposeForRecipient(recipient));
		return transferMetadata;
	}

	private TransferMetadata getTransferMetadata(String paymentReferenceExplanation) {
		TransferMetadata transferMetadata = new TransferMetadata();
		transferMetadata.setClientId("auto-transfer");
		transferMetadata.setPaymentReferenceExplanation(paymentReferenceExplanation);
		return transferMetadata;
	}

	private String buildTransferPurposeForRecipient(Recipient recipient) {
		TransferPurpose transferPurpose = recipient.getReceiverType() == Recipient.ReceiverType.PRIVATE ?
				new TransferPurpose(DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT) : new TransferPurpose(DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT);
		return jsonConverter.fromObject(Arrays.asList(transferPurpose));
	}

	private String extractErrorMessageFromBody(Map body) {
		return ((Collection<Map>)body.get("errors")).stream()
				.map(error -> error.get("code") + " - " + error.get("message"))
				.collect(Collectors.joining(";", "", ""));
	}
}
