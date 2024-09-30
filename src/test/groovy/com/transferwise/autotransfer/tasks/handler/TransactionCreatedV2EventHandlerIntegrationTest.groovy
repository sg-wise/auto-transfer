package com.transferwise.autotransfer.tasks.handler

import com.transferwise.autotransfer.client.payoutcoordinator.PayoutCoordinatorClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.TransactionCreatedV2EventHandlingConfiguration
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.bankstatements.events.TransactionCreatedV2
import com.transferwise.common.domain.TransferMethod
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.constant.ConfidenceDegree
import com.transferwise.linking.constant.LinkType
import com.transferwise.linking.constant.ProposedBy
import com.transferwise.linking.event.CreateLinksCommand
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import java.time.Duration
import java.time.temporal.ChronoUnit

import static com.transferwise.linking.LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1;
import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.anyBoolean
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class TransactionCreatedV2EventHandlerIntegrationTest extends BaseIntegrationSpec {

	@Autowired
	BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository

	def setup() {
		testTaskHelper.resetTasks()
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
        and: "wkp migration is enabled"
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED), anyBoolean())
		when: "On TransferCreatedV2Event"
			wkpTestService.sendJsonMessage(KafkaTopics.BSS_TRANSACTION_READY_TO_BE_LINKED, event.id, event)
		then: "RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING task completes successfully"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(), null, 10)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
		and: "CreateLinksCommand event is sent"
			await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
				def messages = tkmsSentMessagesCollector.getSentJsonMessages(CREATE_LINKS_COMMAND_V1, CreateLinksCommand.class)
				return messages.size() == 1 &&
						messages.stream().anyMatch {
							it.eventSenderName == AsyncLinkingClient.EVENT_SENDER_NAME &&
									it.linkType == LinkType.BOUNCE &&
									it.transactionId == event.id &&
									it.currency == event.currency &&
									it.remarks == "Auto-linked by ${AsyncLinkingClient.EVENT_SENDER_NAME}" &&
									it.reviewedById == AsyncLinkingClient.DEFAULT_REVIEWER_ID &&
									it.proposedBy == ProposedBy.MANUAL &&
									it.amountConfidence == ConfidenceDegree.GREEN &&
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
			testTaskHelper.waitForTaskToRetry(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(), null, 10)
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

	static aTransferCreatedV2Event(withdrawalTransactionId) {
		TransactionCreatedV2.builder()
				.id(TestIdSequenceProvider.nextId)
				.currency(SiteCurrency.USD.name())
				.amount(BigDecimal.valueOf(500))
				.source(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_BALANCE_SOURCE)
				.linkingObjectType(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_LINKING_OBJECT_TYPE)
				.linkingObjectId(withdrawalTransactionId.toString())
				.externalReference("TRANSFER-${withdrawalTransactionId}")
				.state(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_ACTIVE_STATE)
				.build()
	}
}
