package com.transferwise.autotransfer.service.messaging.transfer;

import com.transferwise.tasks.impl.tokafka.IToKafkaSenderService;
import com.transferwise.transfer.api.CancelInitiatedMessage;
import com.transferwise.transfer.api.TransferServiceMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import static com.transferwise.transfer.api.TransferServiceInDestination.CANCEL_INITIATED;

@Slf4j
@Component
public class AsyncTransferClient {

	@Autowired
	private IToKafkaSenderService messageSender;

	public void publishCancelInitiatedEvent(long transferId, String actor) {
		CancelInitiatedMessage message = CancelInitiatedMessage.builder()
				.transferId(transferId)
				.actor(actor)
				.build();
		sendMessage(CANCEL_INITIATED, message);
		log.info("Published CancelInitiatedMessage for transfer #{}", transferId);
	}

	private void sendMessage(String topic, TransferServiceMessage event) {
		IToKafkaSenderService.SendMessageRequest request = new IToKafkaSenderService.SendMessageRequest();
		request.setTopic(topic);
		request.setKey(event.getTransferId().toString());
		request.setPayload(event);
		messageSender.sendMessage(request);
	}
}
