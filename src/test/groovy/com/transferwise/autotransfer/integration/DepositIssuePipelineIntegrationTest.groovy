package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.LinkingServiceMessagingQueue
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.CreateLinksCommand
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder

import java.time.Duration
import java.time.temporal.ChronoUnit

import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.*
import static org.mockito.Mockito.*

class DepositIssuePipelineIntegrationTest extends BaseIntegrationSpec {

	def "Verify random deposit refunded with new transfer" () {
		given: "DepositIssueFound event with RANDOM_DEPOSIT and NOT_APPLICABLE identificationMethod"
			def event = EventFactory.DepositIssueFoundEventBuilder
					.aDepositIssueFoundEvent(DepositIssueType.RANDOM_DEPOSIT, SenderIdentificationMethod.NOT_APPLICABLE)
					.withCreateApprovedSender(true)
					.build()

			initializeSecurityContext()
		and:
			doReturn(TestFixtures.aPersonalProfile()).when(profileClient).getProfileById(eq(event.getSenderProfileId()))
			doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any())

			doReturn(TestFixtures.aQuote()).when(quoteClient).newQuoteWithRecipient(any(), any(), any(), any(), any(), any(), any())
			doReturn(TestFixtures.aTransfer()).when(publicTransferClient).createTransfer(any(), any())
		and: "wkp migration is enabled"
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED), anyBoolean())
        when:
			wkpTestService.sendJsonMessage(LinkingServiceMessagingQueue.DEPOSIT_ISSUE_FOUND, event.transferId, event)
		and: "deposit issue task completes"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.DEPOSIT_ISSUE.name(), event.getBankTransactionId().toString(), 10)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.DEPOSIT_ISSUE.name(),  WkpTwTaskParams.WKP_SUB_TYPE, 10)
            testTaskHelper.waitForTaskToFinish(TaskType.DEPOSIT_ISSUE.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
		and: "wait for linking creation event"
			await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
				def messages = tkmsSentMessagesCollector.getSentJsonMessages(LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1, CreateLinksCommand.class)
				return messages.size() >= 1 &&
						messages.stream().anyMatch {
							it.transactionId == event.getBankTransactionId()
						}
			}
		then:
			noExceptionThrown()
	}

	def "Verify full pipeline for a deposit issue event" () {
		given:
			def event = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderAsa().build()
			initializeSecurityContext()
		and:
			doReturn(TestFixtures.aPersonalProfile()).when(profileClient).getProfileById(eq(event.getSenderProfileId()))
			doReturn([]).when(ninjasClient).getUserTags(anyLong())
			doReturn(true).when(depositAccountClient).hasActiveBalanceDetails(eq(event.getSenderProfileId()), eq(SiteCurrency.findByCode(event.getCurrency())))
			doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse())).when(balanceClient).getActiveAccount(anyLong())
			doReturn(TestFixtures.aQuote()).when(quoteClient).newQuoteWithRecipient(any(), any(), any(), any(), any(), any(), any())
			doReturn(TestFixtures.aTransfer()).when(publicTransferClient).createTransfer(any(), any())
			doReturn(TestFixtures.aDeactivationUserState()).when(deactivationClient).getUserState(anyLong())
        and: "wkp migration is enabled"
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED), anyBoolean())
        when:
			wkpTestService.sendJsonMessage(LinkingServiceMessagingQueue.DEPOSIT_ISSUE_FOUND, event.transferId, event)
		and: "deposit issue task completes"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.DEPOSIT_ISSUE.name(), event.getBankTransactionId().toString(), 10)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.DEPOSIT_ISSUE.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
            testTaskHelper.waitForTaskToFinish(TaskType.DEPOSIT_ISSUE.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
		and: "wait for linking creation event"
			await().atMost(Duration.of(30, ChronoUnit.SECONDS)).until {
				def messages = tkmsSentMessagesCollector.getSentJsonMessages(LinkingServiceMessagingQueue.CREATE_LINKS_COMMAND_V1, CreateLinksCommand.class)
				return messages.size() >= 1 &&
						messages.stream().anyMatch {
							it.transactionId == event.getBankTransactionId()
						}
			}
		then:
			noExceptionThrown()
		and:
			verify(notificationServiceClient, times(1)).sendNotification(argThat{ it -> it.notificationId == DepositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE})
	}

	def initializeSecurityContext() {
		Authentication mockAuth = Mock(Authentication)
		mockAuth.getPrincipal() >> "alma@korte.hu"
		SecurityContextHolder.getContext().setAuthentication(mockAuth)
	}
}
