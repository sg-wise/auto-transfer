package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.ClientException
import com.transferwise.autotransfer.client.quote.QuoteClientException
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.DepositIssueParams
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.LinkingServiceMessagingQueue
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.wise.linkstate.interfaces.legacy.event.CreateLinksCommand
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.reactive.function.client.WebClientResponseException

import java.time.Duration
import java.time.temporal.ChronoUnit

import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.*
import static org.mockito.Mockito.*

class DepositIssuePipelineIntegrationTest extends BaseIntegrationSpec {

    @Autowired
    private DepositIssueTransferPipeline depositIssueTransferPipeline

	def "Verify random deposit refunded with new transfer" () {
		given: "DepositIssueFound event with RANDOM_DEPOSIT and NOT_APPLICABLE identificationMethod"
			def event = EventFactory.DepositIssueFoundEventBuilder
					.aDepositIssueFoundEvent(DepositIssueType.RANDOM_DEPOSIT, SenderIdentificationMethod.NOT_APPLICABLE)
					.withCreateApprovedSender(true)
					.build()

			initializeSecurityContext()
		and:
			doReturn(TestFixtures.aPersonalProfile()).when(profileClient).getProfileById(eq(event.getSenderProfileId()))
			doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createEmptyAccount(any())

			doReturn(TestFixtures.aQuote()).when(quoteClient).newQuoteWithRecipient(any(), any(), any(), any(), any(), any(), any())
			doReturn(TestFixtures.aTransfer()).when(publicTransferClient).createTransfer(any(), any())
        when:
			wkpTestService.sendJsonMessage(LinkingServiceMessagingQueue.DEPOSIT_ISSUE_FOUND, event.transferId, event)
		and: "deposit issue task completes"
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
            doReturn(TestFixtures.aDeactivationUserState()).when(deactivationClient).getUserStateV2(anyLong())
        when:
			wkpTestService.sendJsonMessage(LinkingServiceMessagingQueue.DEPOSIT_ISSUE_FOUND, event.transferId, event)
		and: "deposit issue task completes"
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

    def "Transient exceptions are left to be handled by task processor"() {
        given:
            def event = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderAsa().build()
            def params = DepositIssueParams.from(event)
        and:
            doReturn(TestFixtures.aPersonalProfile()).when(profileClient).getProfileById(eq(event.getSenderProfileId()))
            doReturn([]).when(ninjasClient).getUserTags(anyLong())
            doReturn(TestFixtures.aDeactivationUserState()).when(deactivationClient).getUserStateV2(anyLong())

            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse())).when(balanceClient).getActiveAccount(anyLong())

            def ex = WebClientResponseException.create(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An error occurred",
                new HttpHeaders(),
                new byte[] {},
                null,
                null
            )
            def clientException = new QuoteClientException(ex)
            doThrow(clientException).when(quoteClient).newQuoteWithRecipient(any(), any(), any(), any(), any(), any(), any())
        when:
            depositIssueTransferPipeline.process(params, 1, new Actor(Actor.ActorType.BACKOFFICE_UUID,"00u3lpt41i5mkJ05U011", 123L))
        then:
            thrown(ClientException)
    }

	def initializeSecurityContext() {
		Authentication mockAuth = Mock(Authentication)
		mockAuth.getPrincipal() >> "alma@korte.hu"
		SecurityContextHolder.getContext().setAuthentication(mockAuth)
	}
}
