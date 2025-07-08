package com.transferwise.autotransfer.service.messaging.linking;

import com.google.common.collect.Lists;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.wise.linkstate.interfaces.legacy.LegacyConfidenceDegree;
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
import com.wise.linkstate.interfaces.legacy.ProposedBy;
import com.wise.linkstate.interfaces.legacy.domain.actor.Actor;
import com.wise.linkstate.interfaces.legacy.domain.actor.Actor.ActorType;
import com.wise.linkstate.interfaces.legacy.domain.actor.Actor.ServiceActorName;
import com.wise.linkstate.interfaces.legacy.event.CreateLinksCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1;

@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncLinkingClient {

	private final IKafkaHelper kafkaHelper;

	public static final String EVENT_SENDER_NAME = "auto-transfer";
	public static final Long DEFAULT_REVIEWER_ID = 61227L;

	public void publishCreateLinksCommand(Long transferId, Long transactionId, String currency, double amount, String remark, Long reviewerId, boolean confirm) {
		Long reviewerIdOrDefault = DEFAULT_REVIEWER_ID;
		ProposedBy proposedBy = ProposedBy.FAST_HASH_SEARCH;
        LegacyConfidenceDegree nameAndRefConfidence = LegacyConfidenceDegree.GREEN;
		if (reviewerId != null) {
			proposedBy = ProposedBy.MANUAL;
			reviewerIdOrDefault = reviewerId;
			nameAndRefConfidence = LegacyConfidenceDegree.RED; // set name and reference confidence to RED as we don't run confidence checks here.
		}
        CreateLinksCommand command = CreateLinksCommand.builder()
				.eventSenderName(EVENT_SENDER_NAME)
				.linkType(LegacyLinkType.RECEIVE)
				.transactionId(transactionId)
				.currency(currency)
				.remarks(remark)
				.reviewedById(reviewerIdOrDefault)
                .reviewedByActor(new Actor(ActorType.SERVICE, ServiceActorName.AUTO_TRANSFER.toString()))
                .proposedBy(proposedBy)
				.proposedById(!confirm ? reviewerIdOrDefault : null) // if link is not confirmed, proposedById is used instead of reviewedById
                .proposedByActor(new Actor(ActorType.SERVICE, ServiceActorName.AUTO_TRANSFER.toString()))
				.amountConfidence(LegacyConfidenceDegree.GREEN)
				.referenceConfidence(nameAndRefConfidence)
				.nameConfidence(nameAndRefConfidence)
				.dateConfidence(LegacyConfidenceDegree.GREEN)
				.linksTo(Lists.newArrayList(CreateLinksCommand.LinkTo.builder().objectId(transferId).linkedAmount(amount).objectAmount(amount).build()))
				.requireOpsReview(!confirm)
				.build();
		sendMessage(CREATE_LINKS_COMMAND_V1, command);
		log.info("Published CreateLinksCommand {}", command);
	}

	public void publishCreateLinksCommandForPoiBounce(Long poiId, Long bankTransactionId, String currency, double amount) {
		CreateLinksCommand command = CreateLinksCommand.builder()
				.eventSenderName(EVENT_SENDER_NAME)
				.linkType(LegacyLinkType.BOUNCE)
				.transactionId(bankTransactionId)
				.currency(currency)
				.remarks("Auto-linked by " + EVENT_SENDER_NAME)
				.reviewedById(DEFAULT_REVIEWER_ID)
                .reviewedByActor(new Actor(ActorType.SERVICE, ServiceActorName.AUTO_TRANSFER.toString()))
                .proposedBy(ProposedBy.MANUAL)
                .proposedByActor(new Actor(ActorType.SERVICE, ServiceActorName.AUTO_TRANSFER.toString()))
                .amountConfidence(LegacyConfidenceDegree.GREEN)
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
