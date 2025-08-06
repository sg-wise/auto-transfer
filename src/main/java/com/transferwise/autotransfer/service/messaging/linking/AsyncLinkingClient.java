package com.transferwise.autotransfer.service.messaging.linking;

import com.google.common.collect.Lists;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.transferwise.common.baseutils.UuidUtils;
import com.wise.linkstate.interfaces.legacy.LegacyConfidenceDegree;
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
import com.wise.linkstate.interfaces.legacy.ProposedBy;
import com.wise.linkstate.interfaces.legacy.event.CreateLinksCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.UUID;

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1;

@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncLinkingClient {

	private final IKafkaHelper kafkaHelper;

	public static final String EVENT_SENDER_NAME = "auto-transfer";
	public static final Long DEFAULT_REVIEWER_ID = 61227L;

	public void publishCreateLinksCommand(Long transferId, Long transactionId, String currency, double amount, String remark, Actor reviewer, boolean confirm) {
        boolean isManualReview = reviewer.isManualReview();
        Long effectiveReviewerId = isManualReview ? reviewer.fxId() : DEFAULT_REVIEWER_ID;
        LegacyConfidenceDegree nameAndRefConfidence = isManualReview ?
            LegacyConfidenceDegree.RED : LegacyConfidenceDegree.GREEN; // set name and reference confidence to RED as we don't run confidence checks here.
        ProposedBy proposedBy = isManualReview ? ProposedBy.MANUAL : ProposedBy.FAST_HASH_SEARCH;
        com.wise.linkstate.interfaces.legacy.domain.actor.Actor actor = new com.wise.linkstate.interfaces.legacy.domain.actor.Actor(isManualReview ?
            com.wise.linkstate.interfaces.legacy.domain.actor.Actor.ActorType.BACKOFFICE_UUID : com.wise.linkstate.interfaces.legacy.domain.actor.Actor.ActorType.SERVICE,
            reviewer.getActorName());

        CreateLinksCommand command = CreateLinksCommand.builder()
				.eventSenderName(EVENT_SENDER_NAME)
				.linkType(LegacyLinkType.RECEIVE)
				.transactionId(transactionId)
				.currency(currency)
				.remarks(remark)
				.reviewedById(effectiveReviewerId)
                .reviewedByActor(actor)
                .proposedBy(proposedBy)
				.proposedById(!confirm ? effectiveReviewerId : null) // if link is not confirmed, proposedById is used instead of reviewedById
                .proposedByActor(!confirm ? actor : null)
				.amountConfidence(LegacyConfidenceDegree.GREEN)
				.referenceConfidence(nameAndRefConfidence)
				.nameConfidence(nameAndRefConfidence)
				.dateConfidence(LegacyConfidenceDegree.GREEN)
				.linksTo(Lists.newArrayList(CreateLinksCommand.LinkTo.builder().objectId(transferId).linkedAmount(amount).objectAmount(amount).build()))
				.requireOpsReview(!confirm)
				.build();

        UUID uuid = UuidUtils.generatePrefixCombUuid();
        command.setMessageId(uuid.toString());

        kafkaHelper.sendTransactionalJsonMessage(
            CREATE_LINKS_COMMAND_V1,
            command,
            transactionId.toString(),
            uuid
        );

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
                .reviewedByActor(new com.wise.linkstate.interfaces.legacy.domain.actor.Actor(com.wise.linkstate.interfaces.legacy.domain.actor.Actor.ActorType.SERVICE,
                    com.wise.linkstate.interfaces.legacy.domain.actor.Actor.ServiceActorName.AUTO_TRANSFER.toString()))
                .proposedBy(ProposedBy.MANUAL)
                .amountConfidence(LegacyConfidenceDegree.GREEN)
				.linksTo(Collections.singletonList(CreateLinksCommand.LinkTo.builder()
						.objectId(poiId)
						.linkedAmount(amount)
						.objectAmount(amount)
						.forceFullyLink(true)
						.build()))
				.requireOpsReview(false)
				.build();

        UUID uuid = UuidUtils.generatePrefixCombUuid();
        command.setMessageId(uuid.toString());

        kafkaHelper.sendTransactionalJsonMessage(
            CREATE_LINKS_COMMAND_V1,
            command,
            bankTransactionId.toString(),
            uuid
        );
		log.info("Published CreateLinksCommand {} for poiId={} and bankTransactionId={}", command, poiId, bankTransactionId);
	}
}
