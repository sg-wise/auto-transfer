package com.transferwise.autotransfer.service.messaging.transfer;

import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.common.baseutils.UuidUtils;
import com.transferwise.transfer.api.CancelInitiatedMessage;
import com.transferwise.transfer.api.TransferServiceMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import static com.transferwise.transfer.api.TransferServiceInDestination.CANCEL_INITIATED;

@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncTransferClient {

	private final IKafkaHelper kafkaHelper;

	public void publishCancelInitiatedEvent(long transferId, String actor) {
		CancelInitiatedMessage message = CancelInitiatedMessage.builder()
				.transferId(transferId)
				.actor(actor)
				.build();
		sendMessage(CANCEL_INITIATED, message);
		log.info("Published CancelInitiatedMessage for transfer #{}", transferId);
	}

	private void sendMessage(String topic, TransferServiceMessage event) {
		kafkaHelper.sendTransactionalJsonMessage(topic, event, event.getTransferId().toString(), UuidUtils.generatePrefixCombUuid());
	}
}
