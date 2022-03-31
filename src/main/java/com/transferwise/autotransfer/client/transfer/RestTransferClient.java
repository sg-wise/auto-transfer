package com.transferwise.autotransfer.client.transfer;

import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.transfer.api.CancelInitiatedMessage;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Component
public class RestTransferClient {

	@Autowired
	RestTemplate transferRestTemplate;

	@Autowired
	JsonConverter jsonConverter;

	public void cancelTransfer(Long transferId) {
		var payload = CancelInitiatedMessage.builder()
				.transferId(transferId)
				.actor("auto-transfer")
				.refundRecipientId(null)
				.stateChangeReason(null) // ?
				.build();
		String url = "/v2/event/TransferService.in.cancelInitiated";
		transferRestTemplate.exchange(url, HttpMethod.PUT, new HttpEntity<>(payload), TransferStateChangeEvent.class);
	}
}
