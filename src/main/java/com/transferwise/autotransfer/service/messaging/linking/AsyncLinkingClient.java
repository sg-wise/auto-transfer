package com.transferwise.autotransfer.service.messaging.linking;

import com.google.common.collect.Lists;
import com.transferwise.linking.constant.ConfidenceDegree;
import com.transferwise.linking.constant.LinkType;
import com.transferwise.linking.constant.ProposedBy;
import com.transferwise.linking.event.CreateLinksCommand;
import com.transferwise.tasks.impl.tokafka.IToKafkaSenderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1;

@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncLinkingClient {

	private final IToKafkaSenderService messageSender;

	public void publishCreateLinksCommand(long transferId, long transactionId, String currency, double amount, String remark, Long reviewerId, boolean confirm) {
		CreateLinksCommand command = CreateLinksCommand.builder()
				.eventSenderName("auto-transfer")
				.linkType(LinkType.RECEIVE)
				.transactionId(transactionId)
				.currency(currency)
				.remarks(remark)
				.reviewedById(reviewerId == null ? 61227L : reviewerId)
				.proposedBy(reviewerId == null ? ProposedBy.FAST_HASH_SEARCH : ProposedBy.MANUAL)
				.amountConfidence(ConfidenceDegree.GREEN)
				.referenceConfidence(ConfidenceDegree.GREEN)
				.nameConfidence(ConfidenceDegree.GREEN)
				.dateConfidence(ConfidenceDegree.GREEN)
				.linksTo(Lists.newArrayList(CreateLinksCommand.LinkTo.builder().objectId(transferId).linkedAmount(amount).objectAmount(amount).build()))
				.requireOpsReview(!confirm)
				.build();
		sendMessage(CREATE_LINKS_COMMAND_V1, command);
		log.info("Published CreateLinksCommand {}", command);
	}

	private void sendMessage(String topic, CreateLinksCommand payload) {
		IToKafkaSenderService.SendMessageRequest request = new IToKafkaSenderService.SendMessageRequest();
		request.setTopic(topic);
		request.setPayload(payload);
		messageSender.sendMessage(request);
	}
}
