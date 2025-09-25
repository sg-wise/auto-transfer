package com.transferwise.autotransfer.service.messaging.linking;

import com.google.common.collect.Lists;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.wise.linkstate.interfaces.Actor.ServiceName;
import com.wise.linkstate.interfaces.legacy.LegacyConfidenceDegree;
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
import com.wise.linkstate.interfaces.legacy.ProposedBy;
import com.wise.linkstate.interfaces.legacy.event.CreateLinksCommand;
import jakarta.annotation.Nonnull;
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
	public static final com.wise.linkstate.interfaces.Actor DEFAULT_REVIEWER =
        com.wise.linkstate.interfaces.Actor.forService(ServiceName.AUTO_TRANSFER, DEFAULT_REVIEWER_ID);

	public void publishCreateLinksCommand(
        Long transferId,
        Long transactionId,
        String currency,
        double amount,
        String remark,
        @Nonnull Actor reviewer,
        boolean confirm
    ) {
        boolean isManualReview = reviewer instanceof Actor.BackofficeActor;
        LegacyConfidenceDegree nameAndRefConfidence = isManualReview
            ? LegacyConfidenceDegree.RED
            : LegacyConfidenceDegree.GREEN; // set name and reference confidence to RED as we don't run confidence checks here.
        ProposedBy proposedBy = isManualReview
            ? ProposedBy.MANUAL
            : ProposedBy.FAST_HASH_SEARCH;

        Long reviewedById = reviewer.getFxId().orElse(DEFAULT_REVIEWER_ID);
        var reviewedByActor = reviewer instanceof Actor.BackofficeActor(String backofficeId, Long fxId)
            ? com.wise.linkstate.interfaces.Actor.forBackofficeId(backofficeId, fxId)
            : DEFAULT_REVIEWER;

        CreateLinksCommand command = CreateLinksCommand.builder()
				.eventSenderName(EVENT_SENDER_NAME)
				.linkType(LegacyLinkType.RECEIVE)
				.transactionId(transactionId)
				.currency(currency)
				.remarks(remark)
				.reviewedById(reviewedById)
                .reviewedByActor(reviewedByActor)
                .proposedBy(proposedBy)
				.amountConfidence(LegacyConfidenceDegree.GREEN)
				.referenceConfidence(nameAndRefConfidence)
				.nameConfidence(nameAndRefConfidence)
				.dateConfidence(LegacyConfidenceDegree.GREEN)
				.linksTo(Lists.newArrayList(CreateLinksCommand.LinkTo.builder().objectId(transferId).linkedAmount(amount).objectAmount(amount).build()))
				.requireOpsReview(!confirm)
				.build();

        kafkaHelper.sendTransactionalJsonMessage(
            CREATE_LINKS_COMMAND_V1,
            command,
            transactionId.toString(),
            UUID.fromString(command.getMessageId())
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
                .reviewedByActor(DEFAULT_REVIEWER)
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

        kafkaHelper.sendTransactionalJsonMessage(
            CREATE_LINKS_COMMAND_V1,
            command,
            bankTransactionId.toString(),
            UUID.fromString(command.getMessageId())
        );
		log.info("Published CreateLinksCommand {} for poiId={} and bankTransactionId={}", command, poiId, bankTransactionId);
	}
}
