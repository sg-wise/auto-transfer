package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.AccountTestBuilder
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.publictransfer.api.TransferStatus
import com.transferwise.transfer.api.RequestStateName
import com.wise.balance.interfaces.command.CreateWithdrawalCommand
import com.wise.balance.interfaces.response.WithdrawalResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.TransactionStateValue
import org.springframework.beans.factory.annotation.Autowired

import java.time.Duration
import java.time.temporal.ChronoUnit

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.*

class IneligibleDepositAutoRefundIntegrationTest extends BaseIntegrationSpec {

    @Autowired
    BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def setup() {
        testTaskHelper.makeDelayedTasksInstant()
    }

    def "Automatically refunds deposit transfer to sender if is ineligible profile for deposit"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateUsRecipient().asDefault(true).build()
            def transfer = aTransfer(123L, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.USD.name(), payoutAccount.id)
            def withdrawalResponse = new WithdrawalResponse([id: TestIdSequenceProvider.nextId])
            def withdrawalCommand = CreateWithdrawalCommand.builder()
                .allowedSources(List.of(SiteCurrency.USD))
                .amount(new MoneyValue(BigDecimal.valueOf(123.45), SiteCurrency.findByCode(transfer.getTargetCurrency())))
                .channelName("TRANSFER")
                .channelReferenceId(transfer.getId().toString())
                .state(TransactionStateValue.COMPLETED)
                .build()
        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(false).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, null, 1234L))).when(transferClient).findById(any())
            doReturn(withdrawalResponse).when(balanceClient).createWithdrawal(any(), any(), any())
        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "INELIGIBLE_DEPOSIT_AUTO_REFUND task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.INELIGIBLE_DEPOSIT_AUTO_REFUND.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "Deposit transfer is refunded"
            verify(balanceClient, times(1)).createWithdrawal(eq(profileId), any(), eq(withdrawalCommand))

        and: "Balance withdrawal record is persisted"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                var record = balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.getId())
                return record.isPresent() &&
                    record.get().getWithdrawalTransactionId() == withdrawalResponse.getId()
            }

        then:
            noExceptionThrown()
    }


    def static aTransfer(quoteId, sourceCcy, targetCcy, targetAccount) {
        new PublicTransferDto(
            id: TestIdSequenceProvider.nextId,
            quoteUuid: quoteId,
            sourceCurrency: sourceCcy,
            targetCurrency: targetCcy,
            targetAccount: targetAccount,
            status: TransferStatus.INCOMING_PAYMENT_WAITING
        )
    }

}
