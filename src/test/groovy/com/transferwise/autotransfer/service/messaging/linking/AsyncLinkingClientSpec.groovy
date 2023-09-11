package com.transferwise.autotransfer.service.messaging.linking

import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import com.transferwise.linking.constant.ConfidenceDegree
import com.transferwise.linking.constant.LinkType
import com.transferwise.linking.constant.ProposedBy
import com.transferwise.linking.event.CreateLinksCommand
import spock.lang.Specification

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1

class AsyncLinkingClientSpec extends Specification {
	AsyncLinkingClient client
	IKafkaHelper mockKafkaHelper

	def setup() {
		mockKafkaHelper = Mock(IKafkaHelper)
		client = new AsyncLinkingClient(mockKafkaHelper)
	}

	def "PublishCreateLinksCommand"() {
		when:
			client.publishCreateLinksCommand(11L, 100L, "EUR", 200.0, "A remark", reviewerId, confirm)
		then:
			mockKafkaHelper.sendTransactionalJsonMessage(CREATE_LINKS_COMMAND_V1, _) >> { args ->
				with(args[1] as CreateLinksCommand) {
					assert it.eventSenderName == "auto-transfer"
					assert it.linkType == LinkType.RECEIVE
					assert it.transactionId == 100L
					assert it.currency == "EUR"
					assert it.remarks == "A remark"
					assert it.reviewedById == expectedReviewerId
					assert it.proposedBy == expectedProposedBy
					assert it.proposedById == expectedProposedById
					assert it.amountConfidence == ConfidenceDegree.GREEN
					assert it.referenceConfidence == expectedNameAndRefConfidence
					assert it.nameConfidence == expectedNameAndRefConfidence
					assert it.dateConfidence == ConfidenceDegree.GREEN
					assert it.linksTo.size() == 1
					assert it.linksTo[0].objectId == 11L
					assert it.linksTo[0].linkedAmount == 200.0
					assert it.linksTo[0].objectAmount == 200.0
					assert it.requireOpsReview == !confirm
				}
			}
		where:
			reviewerId | confirm | expectedReviewerId                     | expectedProposedBy          | expectedProposedById                   | expectedNameAndRefConfidence
			null       | true    | AsyncLinkingClient.DEFAULT_REVIEWER_ID | ProposedBy.FAST_HASH_SEARCH | null                                   | ConfidenceDegree.GREEN
			1234L      | true    | 1234L                                  | ProposedBy.MANUAL           | null                                   | ConfidenceDegree.RED
			1234L      | true    | 1234L                                  | ProposedBy.MANUAL           | null                                   | ConfidenceDegree.RED
			null       | false   | AsyncLinkingClient.DEFAULT_REVIEWER_ID | ProposedBy.FAST_HASH_SEARCH | AsyncLinkingClient.DEFAULT_REVIEWER_ID | ConfidenceDegree.GREEN
			1234L      | false   | 1234L                                  | ProposedBy.MANUAL           | 1234L                                  | ConfidenceDegree.RED
	}

	def "PublishCreateLinksCommandForPoiBounce"() {
		when:
			client.publishCreateLinksCommandForPoiBounce(11L, 100L, "EUR", 200.00)
		then:
			mockKafkaHelper.sendTransactionalJsonMessage(CREATE_LINKS_COMMAND_V1, _) >> { args ->
				with(args[1] as CreateLinksCommand) {
					assert it.eventSenderName == "auto-transfer"
					assert it.linkType == LinkType.BOUNCE
					assert it.transactionId == 100L
					assert it.currency == "EUR"
					assert it.remarks == "Auto-linked by auto-transfer"
					assert it.reviewedById == AsyncLinkingClient.DEFAULT_REVIEWER_ID
					assert it.proposedBy == ProposedBy.MANUAL
					assert it.proposedById == null
					assert it.amountConfidence == ConfidenceDegree.GREEN
					assert it.referenceConfidence == null
					assert it.nameConfidence == null
					assert it.dateConfidence == null
					assert it.linksTo.size() == 1
					assert it.linksTo[0].objectId == 11L
					assert it.linksTo[0].linkedAmount == 200.0
					assert it.linksTo[0].objectAmount == 200.0
					assert it.linksTo[0].forceFullyLink == true
					assert it.requireOpsReview == false
				}
			}
	}
}
