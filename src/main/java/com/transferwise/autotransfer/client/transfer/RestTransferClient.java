package com.transferwise.autotransfer.client.transfer;

import com.transferwise.transfer.api.CancelInitiatedMessage;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestTransferClient implements TransferClient {


	@Qualifier("transferRestTemplate")
	private final RestTemplate restTemplate;

	private static final String TRANSFER_CANCELLATION_ENDPOINT = "/v2/event/TransferService.in.cancelInitiated";
	private static final String FIND_TRANSFER_BY_ID = "/v2/transfers/{transferId}";

	@Override
	// todo: check with Janos, if calling this sync endpoint is needed or can this be a kafka msg.
	public void cancelTransfer(Long transferId) {
		var payload = CancelInitiatedMessage.builder()
				.transferId(transferId)
				.actor("auto-transfer")
				.refundRecipientId(null)
				.stateChangeReason(null) // ?
				.build();
		restTemplate.exchange(TRANSFER_CANCELLATION_ENDPOINT, HttpMethod.PUT, new HttpEntity<>(payload), TransferStateChangeEvent.class);
	}

	@Override
	public Optional<TransferDto> findById(Long transferId) {
		try {
			var result = restTemplate.getForObject(FIND_TRANSFER_BY_ID, TransferDto.class, transferId);
			return Optional.ofNullable(result);
		} catch (HttpClientErrorException ex) {
			if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
				return Optional.empty();
			}
			throw ex;
		}
	}
}
