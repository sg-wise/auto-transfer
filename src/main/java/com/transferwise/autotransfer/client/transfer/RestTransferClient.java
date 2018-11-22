package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.UUID;

@Slf4j
@Component
public class RestTransferClient implements TransferClient {

	RestTemplate restTemplate;

	@Autowired
	FeignTransferClient feignTransferClient;

/*	@Autowired
	public RestTransferClient(@Qualifier("publicTransferRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	} */

	public RestTransferClient(FeignTransferClient feignTransferClient) {
		this.feignTransferClient = feignTransferClient;
	}


	@Override
	public Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                           Long userId) {
		try {
			TransferCreationCommand transferCreationCommand = createTransferCommand(quoteResponse, recipient, userId);
			PublicTransferDto transferDto = feignTransferClient.createTransfer(UUID.randomUUID(), transferCreationCommand);
			return transferDto.getId();
		} catch (Exception e) {
			log.error(e.getLocalizedMessage());
			throw new TransferClientException();
		}
	}

	private TransferCreationCommand createTransferCommand(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                                                        Long userId) {
		// TODO: Check if there is a pending transfer with which we can reuse

		TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
		transferCreationCommand.setPaymentReference("auto-transfer");
		transferCreationCommand.setRecipientId(recipient.getId());
		transferCreationCommand.setTransferMetadata(getTransferMetadata(recipient));
		transferCreationCommand.setQuoteUuid(quoteResponse.getId());
		transferCreationCommand.setUserId(userId);

		return transferCreationCommand;
	}


	private TransferMetadata getTransferMetadata(Recipient recipient) {
		String transferPurpose = recipient.getReceiverType() == Recipient.ReceiverType.PRIVATE ?
				DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT : DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT;

		TransferMetadata transferMetadata = new TransferMetadata();
		transferMetadata.setTransferPurposes(transferPurpose);
		transferMetadata.setPaymentReferenceExplanation("Incoming balance deposit Auto Transfer");
		transferMetadata.setUserAccountPurpose(transferPurpose);
		return transferMetadata;
	}

	private static HttpHeaders transferCreateHeaders(String idempotenceIdentificator) {
		HttpHeaders headers = new HttpHeaders();
		headers.add("X-idempotence-uuid", idempotenceIdentificator);
		return headers;
	}
}
