package com.transferwise.autotransfer.tasks.handler

import com.transferwise.autotransfer.client.payoutcoordinator.PayoutCoordinatorClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.persistence.model.AlipayPlusPartialRefund
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal
import com.transferwise.autotransfer.persistence.repository.AlipayPlusPartialRefundRepository
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.TransactionCreatedV2EventHandlingConfiguration
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.bankstatements.events.TransactionCreatedV2
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.ninjas.interfaces.payout.enums.TransferMethod
import com.transferwise.transfer.api.CancelInitiatedMessage
import com.wise.linkstate.interfaces.Actor
import com.wise.linkstate.interfaces.legacy.LegacyConfidenceDegree
import com.wise.linkstate.interfaces.legacy.LegacyLinkType
import com.wise.linkstate.interfaces.legacy.ProposedBy
import com.wise.linkstate.interfaces.legacy.event.CreateLinksCommand
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import java.time.Duration
import java.time.temporal.ChronoUnit

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1
import static com.transferwise.transfer.api.TransferServiceInDestination.CANCEL_INITIATED
import static org.awaitility.Awaitility.await
import static org.mockito.Mockito.doReturn

class TransactionCreatedV2EventHandlerIntegrationTest extends BaseIntegrationSpec {

	@Autowired
	BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository

	@Autowired
	AlipayPlusPartialRefundRepository alipayPlusPartialRefundRepository

	def setup() {
		testTaskHelper.resetTasks()
	}

	def cleanup() {
		alipayPlusPartialRefundRepository.deleteAll()
	}

	def "CreateLinksCommand event published on processing TransferCreatedV2 event successfully"() {
		given:
			def depositTransferId = TestIdSequenceProvider.nextId
			def withdrawalTransactionId = TestIdSequenceProvider.nextId
			def poiId = TestIdSequenceProvider.nextId

			def event = aTransferCreatedV2Event(withdrawalTransactionId)
		and:
			balanceDepositWithdrawalRepository.save(BalanceDepositWithdrawal.builder()
					.depositTransferId(depositTransferId)
					.withdrawalTransactionId(withdrawalTransactionId)
					.build())
		and:
			doReturn(
					Arrays.asList(
							PayoutCoordinatorClient.PayoutInstructionDto.builder()
									.id(poiId)
									.state(PayoutCoordinatorClient.State.TRANSFERRED.name())
									.amount(event.getAmount())
									.currencyCode(event.getCurrency())
									.transferMethod(TransferMethod.BALANCE.name())
									.build()
					)
			).when(payoutCoordinatorClient).getPayoutInstructionsByFlow(PayoutCoordinatorClient.FlowType.TARGET, depositTransferId)
		when: "On TransferCreatedV2Event"
			wkpTestService.sendJsonMessage(KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED, event.id, event)
		then: "RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
		and: "CreateLinksCommand event is sent"
			await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
				def messages = tkmsSentMessagesCollector.getSentJsonMessages(CREATE_LINKS_COMMAND_V1, CreateLinksCommand.class)
				return messages.size() == 1 &&
						messages.stream().anyMatch {
							it.eventSenderName == AsyncLinkingClient.EVENT_SENDER_NAME &&
									it.linkType == LegacyLinkType.BOUNCE &&
									it.transactionId == event.id &&
									it.currency == event.currency &&
									it.remarks == "Auto-linked by ${AsyncLinkingClient.EVENT_SENDER_NAME}" &&
									it.reviewedByActor.type == Actor.Type.SERVICE &&
									it.reviewedByActor.actor == Actor.ServiceName.AUTO_TRANSFER.name() &&
									it.proposedBy == ProposedBy.MANUAL &&
									it.amountConfidence == LegacyConfidenceDegree.GREEN &&
									it.linksTo[0].objectId == poiId &&
									it.linksTo[0].linkedAmount == event.getAmount().doubleValue() &&
									it.linksTo[0].objectAmount == event.getAmount().doubleValue() &&
									it.linksTo[0].forceFullyLink
							!it.requireOpsReview
						}
			}
		and:
			noExceptionThrown()
	}

	@Unroll
	def "CreateLinksCommand event not published on processing TransferCreatedV2 event when poi & bank transaction does not meet linking conditions"() {
		given:
			def depositTransferId = TestIdSequenceProvider.nextId
			def withdrawalTransactionId = TestIdSequenceProvider.nextId
			def poiId = TestIdSequenceProvider.nextId

			def event = aTransferCreatedV2Event(withdrawalTransactionId)
		and:
			balanceDepositWithdrawalRepository.save(BalanceDepositWithdrawal.builder()
					.depositTransferId(depositTransferId)
					.withdrawalTransactionId(withdrawalTransactionId)
					.build())
		and:
			doReturn(
					Arrays.asList(
							PayoutCoordinatorClient.PayoutInstructionDto.builder()
									.id(poiId)
									.state(poiState.name())
									.amount(BigDecimal.valueOf(poiAmount))
									.currencyCode(poiCurrency)
									.transferMethod(poiTransferMethod.name())
									.build()
					)
			).when(payoutCoordinatorClient).getPayoutInstructionsByFlow(PayoutCoordinatorClient.FlowType.TARGET, depositTransferId)
		when: "On TransferCreatedV2Event"
			wkpTestService.sendJsonMessage(KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED, event.id, event)
		then: "RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING task fails"
			testTaskHelper.waitForTaskToRetry(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
		and: "CreateLinksCommand event is not sent"
			def messages = tkmsSentMessagesCollector.getSentJsonMessages(CREATE_LINKS_COMMAND_V1, CreateLinksCommand.class)
			messages.isEmpty()
		where:
			poiAmount | poiCurrency             | poiState                                   | poiTransferMethod
			500       | SiteCurrency.SGD.name() | PayoutCoordinatorClient.State.TRANSFERRED  | TransferMethod.BALANCE
			300       | SiteCurrency.USD.name() | PayoutCoordinatorClient.State.TRANSFERRED  | TransferMethod.BALANCE
			500       | SiteCurrency.USD.name() | PayoutCoordinatorClient.State.BOUNCED_BACK | TransferMethod.BALANCE
			500       | SiteCurrency.USD.name() | PayoutCoordinatorClient.State.TRANSFERRED  | TransferMethod.SWIFT
	}

	def "Alipay+ refund linking publishes CreateLinksCommand and CancelInitiatedEvent"() {
		given:
			def refundTransferId = TestIdSequenceProvider.nextId
			def refundRequestId = "RR_${TestIdSequenceProvider.nextId}"
			def event = anAlipayPlusRefundEvent(refundRequestId)

		and:
			alipayPlusPartialRefundRepository.save(AlipayPlusPartialRefund.builder()
				.refundRequestId(refundRequestId)
				.refundTransferId(refundTransferId)
				.build())

		when: "On Alipay+ partial refund TransactionCreatedV2 event"
			wkpTestService.sendJsonMessage(KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED, event.id, event)

		then: "ALIPAY_PLUS_REFUND_LINKING task completes successfully"
			testTaskHelper.waitForTaskToFinish(TaskType.ALIPAY_PLUS_REFUND_LINKING.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

		and: "CreateLinksCommand event is sent with correct fields"
			await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
				def messages = tkmsSentMessagesCollector.getSentJsonMessages(CREATE_LINKS_COMMAND_V1, CreateLinksCommand.class)
				return messages.size() == 1 &&
					messages.stream().anyMatch {
						it.eventSenderName == AsyncLinkingClient.EVENT_SENDER_NAME &&
							it.linkType == LegacyLinkType.RECEIVE &&
							it.transactionId == event.id &&
							it.currency == event.currency &&
							it.remarks == "Alipay+ partial refund receive link" &&
							it.reviewedByActor.type == Actor.Type.SERVICE &&
							it.reviewedByActor.actor == Actor.ServiceName.AUTO_TRANSFER.name() &&
							it.proposedBy == ProposedBy.FAST_HASH_SEARCH &&
							it.amountConfidence == LegacyConfidenceDegree.GREEN &&
							it.linksTo[0].objectId == refundTransferId &&
							it.linksTo[0].linkedAmount == event.getAmount().doubleValue() &&
							it.linksTo[0].objectAmount == event.getAmount().doubleValue() &&
							!it.requireOpsReview
					}
			}

		and: "CancelInitiatedEvent is sent for the refund transfer"
			await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
				def messages = tkmsSentMessagesCollector.getSentJsonMessages(CANCEL_INITIATED, CancelInitiatedMessage.class)
				return messages.size() == 1 &&
					messages.stream().anyMatch {
						it.transferId == refundTransferId &&
							it.actor == "apac-partners"
					}
			}

		and:
			noExceptionThrown()
	}

	def "Alipay+ refund linking retries when no mapping found"() {
		given:
			def refundRequestId = "RR_${TestIdSequenceProvider.nextId}"
			def event = anAlipayPlusRefundEvent(refundRequestId)

		when: "On Alipay+ partial refund event without a mapping"
			wkpTestService.sendJsonMessage(KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED, event.id, event)

		then: "ALIPAY_PLUS_REFUND_LINKING task completes (handler warns and skips)"
			testTaskHelper.waitForTaskToFinish(TaskType.ALIPAY_PLUS_REFUND_LINKING.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

		and: "No CreateLinksCommand or CancelInitiatedEvent is sent"
			tkmsSentMessagesCollector.getSentJsonMessages(CREATE_LINKS_COMMAND_V1, CreateLinksCommand.class).isEmpty()
			tkmsSentMessagesCollector.getSentJsonMessages(CANCEL_INITIATED, CancelInitiatedMessage.class).isEmpty()
	}

	static aTransferCreatedV2Event(withdrawalTransactionId) {
		TransactionCreatedV2.builder()
				.id(TestIdSequenceProvider.nextId)
                .eventUuid(UUID.randomUUID())
				.currency(SiteCurrency.USD.name())
				.amount(BigDecimal.valueOf(500))
				.source(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_BALANCE_SOURCE)
				.linkingObjectType(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_LINKING_OBJECT_TYPE)
				.linkingObjectId(withdrawalTransactionId.toString())
				.externalReference("TRANSFER-${withdrawalTransactionId}")
				.state(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_ACTIVE_STATE)
				.build()
	}

	static anAlipayPlusRefundEvent(String refundRequestId) {
		TransactionCreatedV2.builder()
				.id(TestIdSequenceProvider.nextId)
				.eventUuid(UUID.randomUUID())
				.currency(SiteCurrency.USD.name())
				.amount(BigDecimal.valueOf(500))
				.source("ALIPAY_PLUS_JSON")
				.externalReference("${refundRequestId}_PARTIAL_REFUND")
				.state(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_ACTIVE_STATE)
				.build()
	}
}
