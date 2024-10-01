package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.persistence.model.AutoTransfer
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.transfer.api.RequestStateName
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.response.WithdrawalResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.TransactionStateValue
import org.springframework.beans.factory.annotation.Autowired

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferStateChangeEvent
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyBoolean
import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class ReceiveOnlyRefundingOnTransferCancellationIntegrationTest extends BaseIntegrationSpec {

	@Autowired
	AutoTransferRepository autoTransferRepository

	@Autowired
	BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository

	def setup() {
		testTaskHelper.makeDelayedTasksInstant()
	}

	def "Create a balance withdraw to refund the deposit transfer, if deposit-event corresponds to a refund due to transfer cancellation" () {
		given:
			def depositTransferId = TestIdSequenceProvider.nextId
			def autoTransferId = TestIdSequenceProvider.nextId
			def profileId = TestIdSequenceProvider.nextId
			def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
			def autoTransferAmount = BigDecimal.valueOf(1234.56)

		and: "profile is RECEIVE_ONLY"
			doReturn(profile).when(profileClient).getProfileById(profileId)
			doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
			doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
			doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))

		and: "deposit transfer is successful"
			def depositTransfer = aTransferDto(depositTransferId, RequestStateName.TRANSFERRED)
			depositTransfer.targetValue = autoTransferAmount
			doReturn(Optional.of(depositTransfer)).when(transferClient).findById(eq(depositTransferId))

		and: "Add dummy record to auto_transfer table (to mock auto-transfer created due to deposit)"
			def initialDepositEvent = EventFactory.DepositEventBuilder.aDepositEvent().withProfileId(profileId).withChannelReferenceId(depositTransferId.toString()).build()
			createMockAutoTransferCreatedRecord(initialDepositEvent, autoTransferId)

		and: "Payout transfer was cancelled / refunded"
			def payoutTransfer = aTransferDto(autoTransferId, RequestStateName.REFUNDED)
			doReturn(Optional.of(payoutTransfer)).when(transferClient).findById(eq(autoTransferId))

		and: "Balance service successfully handles withdrawal"
			def withdrawalResponse = new WithdrawalResponse([id: TestIdSequenceProvider.nextId])
			doReturn(withdrawalResponse).when(balanceClient).createWithdrawal(any(), any(), any())

		when: "Event is sent corresponding to payout transfer cancellation"
			def autoTransferCancellationDepositEvent =
					EventFactory.DepositEventBuilder.aDepositEvent().withProfileId(profileId).withChannelReferenceId(autoTransferId.toString()).build()
			wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, autoTransferCancellationDepositEvent.stepId, autoTransferCancellationDepositEvent)

		and: "Wait for RECEIVE_ONLY_DEPOSIT task completes successfully"
			testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), null, 10)

		and: "Balance withdrawal was done with correct params"
			verify(balanceClient, times(1)).createWithdrawal(eq(profileId), any(UUID.class), argThat({
				it -> it.amount.get().equals(new MoneyValue(autoTransferAmount, SiteCurrency.USD)) &&
						it.allowedSources.size() == 1 && it.allowedSources.contains(SiteCurrency.USD) &&
						it.state == TransactionStateValue.COMPLETED &&
						it.channelName == "TRANSFER" &&
						it.channelReferenceId == depositTransferId.toString()
			}))

		then: "Mapping between withdrawal transaction-id and deposit transfer that we are cancelling is persisted correctly"
			balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.id)
					.filter{ it -> it.getDepositTransferId() == depositTransferId }
					.isPresent()

		and: "RECEIVE_ONLY_COMPLIANCE_CHECK task completes successfully"
			testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

		and:
			noExceptionThrown()
	}

	def "On deposit-transfer bounce-back, cancel the deposit transfer and refund" () {
		given:
			def depositTransfer = aTransferDto(TestIdSequenceProvider.nextId, RequestStateName.BOUNCED_BACK)
			def transferStateChangeEvent = aTransferStateChangeEvent(depositTransfer)

		and: "balance withdrawal was done for transfer"
			transactionsHelper.withTransaction().asNew().call {
				balanceDepositWithdrawalRepository.save(
						BalanceDepositWithdrawal.builder()
								.depositTransferId(depositTransfer.id)
								.withdrawalTransactionId(TestIdSequenceProvider.nextId)
								.build()
				)
			}
        and: "wkp migration is enabled"
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED), anyBoolean())
		when: "Deposit transfer bounces back"
			wkpTestService.sendJsonMessage(KafkaTopics.TRANSFER_STATE_CHANGE, transferStateChangeEvent.transferId, transferStateChangeEvent)
		and: "Wait for RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_CANCELLATION.name(), null, 10)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_CANCELLATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_CANCELLATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
		and: "Then, deposit transfer is cancelled"
			verify(transferClient, times(1)).cancelTransfer(eq(depositTransfer.id))

		then:
			noExceptionThrown()
	}

	def createMockAutoTransferCreatedRecord(DepositEvent depositEvent, Long createdTransferId) {
		transactionsHelper.withTransaction().asNew().call{
			autoTransferRepository.save(
					AutoTransfer.builder()
							.sourceEventType(AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT.name())
							.sourceEventId(depositEvent.getStepId().toString())
							.sourceEventMetadata(jsonConverter.fromObject(depositEvent))
							.flowType(AutoTransfer.FlowType.RECEIVE_ONLY_PAYOUT.name())
							.transferId(createdTransferId)
							.build());
		}
	}
}
