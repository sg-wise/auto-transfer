package com.transferwise.autotransfer.service.messaging.linking;

import com.google.common.collect.Lists;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.linking.constant.ConfidenceDegree;
import com.transferwise.linking.constant.LinkType;
import com.transferwise.linking.constant.ProposedBy;
import com.transferwise.linking.event.CreateLinksCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Objects;

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1;

@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncLinkingClient {

	private final IKafkaHelper kafkaHelper;

	public static final String EVENT_SENDER_NAME = "auto-transfer";
	public static final Long DEFAULT_REVIEWER_ID = 61227L;

	public void publishCreateLinksCommand(Long transferId, Long transactionId, String currency, double amount, String remark, Long reviewerId, boolean confirm) {
        Long reviewerIdOrDefault = reviewerId == null ? DEFAULT_REVIEWER_ID : reviewerId;
        boolean isRequiredOpsReview = !confirm || !Objects.equals(reviewerIdOrDefault, DEFAULT_REVIEWER_ID);
        CreateLinksCommand command = CreateLinksCommand.builder()
				.eventSenderName(EVENT_SENDER_NAME)
				.linkType(LinkType.RECEIVE)
				.transactionId(transactionId)
				.currency(currency)
				.remarks(remark)
				.reviewedById(reviewerIdOrDefault)
				.proposedBy(reviewerId == null ? ProposedBy.FAST_HASH_SEARCH : ProposedBy.MANUAL)
				.proposedById(!confirm ? reviewerIdOrDefault : null) // if link is not confirmed, proposedById is used instead of reviewedById
				.amountConfidence(ConfidenceDegree.GREEN)
				.referenceConfidence(ConfidenceDegree.GREEN)
				.nameConfidence(ConfidenceDegree.GREEN)
				.dateConfidence(ConfidenceDegree.GREEN)
				.linksTo(Lists.newArrayList(CreateLinksCommand.LinkTo.builder().objectId(transferId).linkedAmount(amount).objectAmount(amount).build()))
				.requireOpsReview(isRequiredOpsReview)
				.build();
		sendMessage(CREATE_LINKS_COMMAND_V1, command);
		log.info("Published CreateLinksCommand {}", command);
	}

	public void publishCreateLinksCommandForPoiBounce(Long poiId, Long bankTransactionId, String currency, double amount) {
		CreateLinksCommand command = CreateLinksCommand.builder()
				.eventSenderName(EVENT_SENDER_NAME)
				.linkType(LinkType.BOUNCE)
				.transactionId(bankTransactionId)
				.currency(currency)
				.remarks("Auto-linked by " + EVENT_SENDER_NAME)
				.reviewedById(DEFAULT_REVIEWER_ID)
				.proposedBy(ProposedBy.MANUAL)
				.amountConfidence(ConfidenceDegree.GREEN)
				.linksTo(Collections.singletonList(CreateLinksCommand.LinkTo.builder()
						.objectId(poiId)
						.linkedAmount(amount)
						.objectAmount(amount)
						.forceFullyLink(true)
						.build()))
				.requireOpsReview(false)
				.build();

		sendMessage(CREATE_LINKS_COMMAND_V1, command);
		log.info("Published CreateLinksCommand {} for poiId={} and bankTransactionId={}", command, poiId, bankTransactionId);
	}

	private void sendMessage(String topic, CreateLinksCommand payload) {
		kafkaHelper.sendTransactionalJsonMessage(topic, payload);
	}
}
