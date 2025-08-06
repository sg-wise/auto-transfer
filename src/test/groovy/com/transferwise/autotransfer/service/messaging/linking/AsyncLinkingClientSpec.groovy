package com.transferwise.autotransfer.service.messaging.linking

import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import com.wise.linkstate.interfaces.legacy.LegacyConfidenceDegree
import com.wise.linkstate.interfaces.legacy.LegacyLinkType
import com.wise.linkstate.interfaces.legacy.ProposedBy
import com.wise.linkstate.interfaces.legacy.domain.actor.Actor
import com.wise.linkstate.interfaces.legacy.event.CreateLinksCommand
import spock.lang.Specification

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1

class AsyncLinkingClientSpec extends Specification {
	AsyncLinkingClient client
	IKafkaHelper mockKafkaHelper

    static final String AUTO_TRANSFER_ACTOR_NAME = "AUTO_TRANSFER"
    static final String BACKOFFICE_UUID = "00u3lpt41i5mkJ05U0x7"

	def setup() {
		mockKafkaHelper = Mock(IKafkaHelper)
		client = new AsyncLinkingClient(mockKafkaHelper)
	}

    def "PublishCreateLinksCommand"() {
        when:
            def reviewer = new com.transferwise.autotransfer.service.messaging.domain.actor.Actor(isServiceActor ? com.transferwise.autotransfer.service.messaging.domain.actor.Actor.ActorType.SERVICE: com.transferwise.autotransfer.service.messaging.domain.actor.Actor.ActorType.BACKOFFICE_UUID, reviewerBoId, reviewerId)
            client.publishCreateLinksCommand(11L, 100L, "EUR", 200.0, "A remark", reviewer, confirm)
        then:
            mockKafkaHelper.sendTransactionalJsonMessage(CREATE_LINKS_COMMAND_V1, _, 100L, _) >> { args ->
                with(args[1] as CreateLinksCommand) {
                    assert it.eventSenderName == "auto-transfer"
                    assert it.linkType == LegacyLinkType.RECEIVE
                    assert it.transactionId == 100L
                    assert it.currency == "EUR"
                    assert it.remarks == "A remark"
                    assert it.reviewedById == expectedReviewerId
                    assert it.reviewedByActor.getActorType() == (isServiceActor ? Actor.ActorType.SERVICE: Actor.ActorType.BACKOFFICE_UUID)
                    assert it.reviewedByActor.getActor() == expectedReviewedByActorName
                    assert it.proposedBy == expectedProposedBy
                    assert it.proposedById == expectedProposedById
                    if (expectedProposedById != null) {
                        assert it.proposedByActor?.getActorType() == (isServiceActor ? Actor.ActorType.SERVICE: Actor.ActorType.BACKOFFICE_UUID)
                        assert it.proposedByActor?.getActor() == expectedProposedByActorName
                    } else {
                        assert it.proposedByActor == null
                    }
                    assert it.amountConfidence == LegacyConfidenceDegree.GREEN
                    assert it.referenceConfidence == expectedNameAndRefConfidence
                    assert it.nameConfidence == expectedNameAndRefConfidence
                    assert it.dateConfidence == LegacyConfidenceDegree.GREEN
                    assert it.linksTo.size() == 1
                    assert it.linksTo[0].objectId == 11L
                    assert it.linksTo[0].linkedAmount == 200.0
                    assert it.linksTo[0].objectAmount == 200.0
                    assert it.requireOpsReview == !confirm
                }
            }
        where:
            reviewerId | reviewerBoId               | isServiceActor  | confirm | expectedReviewerId                     | expectedProposedByActorName | expectedReviewedByActorName  | expectedProposedBy          | expectedProposedById                   | expectedNameAndRefConfidence
            1234L      | BACKOFFICE_UUID            | false           | true    | 1234L                                  | AUTO_TRANSFER_ACTOR_NAME    | BACKOFFICE_UUID              | ProposedBy.MANUAL           | null                                   | LegacyConfidenceDegree.RED
            1234L      | BACKOFFICE_UUID            | false           | false   | 1234L                                  | BACKOFFICE_UUID             | BACKOFFICE_UUID              | ProposedBy.MANUAL           | 1234L                                  | LegacyConfidenceDegree.RED
            61227L     | AUTO_TRANSFER_ACTOR_NAME   | true            | true    | AsyncLinkingClient.DEFAULT_REVIEWER_ID | AUTO_TRANSFER_ACTOR_NAME    | AUTO_TRANSFER_ACTOR_NAME     | ProposedBy.FAST_HASH_SEARCH | null                                   | LegacyConfidenceDegree.GREEN
            61227L     | AUTO_TRANSFER_ACTOR_NAME   | true            | false   | AsyncLinkingClient.DEFAULT_REVIEWER_ID | AUTO_TRANSFER_ACTOR_NAME    | AUTO_TRANSFER_ACTOR_NAME     | ProposedBy.FAST_HASH_SEARCH | AsyncLinkingClient.DEFAULT_REVIEWER_ID | LegacyConfidenceDegree.GREEN
    }


	def "PublishCreateLinksCommandForPoiBounce"() {
		when:
			client.publishCreateLinksCommandForPoiBounce(11L, 100L, "EUR", 200.00)
		then:
			mockKafkaHelper.sendTransactionalJsonMessage(CREATE_LINKS_COMMAND_V1, _, 100L, _) >> { args ->
				with(args[1] as CreateLinksCommand) {
					assert it.eventSenderName == "auto-transfer"
					assert it.linkType == LegacyLinkType.BOUNCE
					assert it.transactionId == 100L
					assert it.currency == "EUR"
					assert it.remarks == "Auto-linked by auto-transfer"
					assert it.reviewedById == AsyncLinkingClient.DEFAULT_REVIEWER_ID
                    assert it.reviewedByActor.getActorType() == Actor.ActorType.SERVICE
                    assert it.reviewedByActor.getActor() == AUTO_TRANSFER_ACTOR_NAME
                    assert it.proposedBy == ProposedBy.MANUAL
					assert it.proposedById == null
                    assert it.proposedByActor == null
					assert it.amountConfidence == LegacyConfidenceDegree.GREEN
					assert it.referenceConfidence == null
					assert it.nameConfidence == null
					assert it.dateConfidence == null
					assert it.linksTo.size() == 1
					assert it.linksTo[0].objectId == 11L
					assert it.linksTo[0].linkedAmount == 200.0
					assert it.linksTo[0].objectAmount == 200.0
					assert it.linksTo[0].forceFullyLink == true
					assert !it.requireOpsReview
				}
			}
	}
}
