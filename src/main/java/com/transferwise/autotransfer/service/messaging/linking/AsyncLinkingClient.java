package com.transferwise.autotransfer.service.messaging.linking;

import com.transferwise.linking.constant.LinkType;
import com.transferwise.linking.constant.ProposedBy;
import com.transferwise.linking.event.CreateLinkEvent;
import com.transferwise.tasks.impl.tokafka.IToKafkaSenderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINK;

@Slf4j
@Component
public class AsyncLinkingClient {

	@Autowired
	private IToKafkaSenderService messageSender;

	public void publishCreateLinkEvent(long transferId, long bankTransactionId, double amount, String remark) {
		CreateLinkEvent message = new CreateLinkEvent();
		message.setLinkType(LinkType.RECEIVE);
		message.setObjectId(transferId);
		message.setTransactionId(bankTransactionId);
		message.setAmount(amount);
		message.setRemarks(remark);
		message.setIsConfirmed(false);
		message.setProposedBy(ProposedBy.FAST_HASH_SEARCH);
		sendMessage(CREATE_LINK, message);
		log.info("Published CancelInitiatedMessage for transfer #{}", transferId);
	}

	private void sendMessage(String topic, CreateLinkEvent event) {
		IToKafkaSenderService.SendMessageRequest request = new IToKafkaSenderService.SendMessageRequest();
		request.setTopic(topic);
		request.setKey(event.getTransactionId().toString());
		request.setPayload(event);
		messageSender.sendMessage(request);
	}
}
