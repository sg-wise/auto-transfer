package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.client.verification.InternalVerificationClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.fx.verification.interfaces.model.CredentialStateResponse
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import com.transferwise.verification.evidence.client.api.EvidenceState
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType
import io.micrometer.core.instrument.MeterRegistry
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.factory.TransferFactory.aTransfer
import static com.transferwise.autotransfer.factory.TransferFactory.featureChargeTransferAttribute

class ReceiveOnlyDepositTaskProcessorTest extends Specification {

    ReceiveOnlyDepositTaskProcessor processor

    BalanceClient balanceClient = Mock()
    ReceiveOnlyDepositAutoTransferProcessor payoutToLocalAccount = Mock()
    ReceiveOnlyDepositRefundProcessor refundBackToSender = Mock()
    ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService = Mock()
    TransferClient transferClient = Mock()
    MeterRegistry meterRegistry = Mock()
    AutoTransferRepository autoTransferRepository = Mock()
    FeatureServiceClient featureServiceClient = Mock()
    NotificationService notificationService = Mock()
    ReceiveOnlyProfileHandlerProvider receiveOnlyProfileHandlerProvider = Mock()
    ReceiveOnlyProfileHandler profileHandler = Mock()
    AccountDetailsClient accountDetailsClient = Mock()
    InternalVerificationClient verificationClient = Mock()
    ISystemOptionService systemOptionService = Mock()
    TaskConfigurationHelper taskConfigurationHelper = Mock()

    def setup() {
        receiveOnlyProfileHandlerProvider.getApplicableProfileHandler(_) >> profileHandler
        processor = new ReceiveOnlyDepositTaskProcessor(balanceClient, payoutToLocalAccount, refundBackToSender, receiveOnlyComplianceCheckService,
            transferClient, meterRegistry, autoTransferRepository, featureServiceClient, notificationService, receiveOnlyProfileHandlerProvider,
            accountDetailsClient, verificationClient, systemOptionService, taskConfigurationHelper)
    }

    def "isTransactional is false"() {
        expect:
            !processor.isTransactional(null)
    }

    @Unroll
    def "when deposit event source currency(#sourceCurrency) or target currency(#targetCurrency) is blacklisted currency auto-refunds"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.getProfileId()
            def task = aTask()
            balanceClient.isProfileReceiveOnlyEligible(profileId) >> true
            featureServiceClient.isEnabledForProfile(processor.SKIP_AUTO_TRANSFER_FOR_PROFILE, profileId) >> false
            transferClient.findById(_) >> Optional.of(aTransfer(null, sourceCurrency, targetCurrency))
        when:
            def result = processor.processInternal(depositEvent, task)
        then:
            0 * profileHandler.getDepositAmountLimits(_)
            0 * receiveOnlyComplianceCheckService.notifyForInvalidAmount(_)
            0 * payoutToLocalAccount.execute(_, _, _)
            0 * autoTransferRepository.existsAutoTransfersByProfileId(profileId)
            1 * refundBackToSender.execute(depositEvent, _, ReceiveOnlyDepositProcessor.ProcessingEventType.BLACKLISTED_CURRENCY)
            1 * receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), task.getId(), ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER)
            noExceptionThrown()
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
        where:
            sourceCurrency   | targetCurrency
            SiteCurrency.INR | SiteCurrency.USD
            SiteCurrency.PKR | SiteCurrency.USD
            SiteCurrency.USD | SiteCurrency.INR
            SiteCurrency.USD | SiteCurrency.PKR
            SiteCurrency.MYR | SiteCurrency.INR
    }

    def "auto refund when deposit is due to M2E flow & business is not verified"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.getProfileId()
            def task = aTask()
            def transfer = aTransfer(null, SiteCurrency.USD, SiteCurrency.USD, 1L, null, 123L)
            balanceClient.isProfileReceiveOnlyEligible(profileId) >> true
            featureServiceClient.isEnabledForProfile(processor.SKIP_AUTO_TRANSFER_FOR_PROFILE, profileId) >> false
            transferClient.findById(_) >> Optional.of(transfer)
            systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_M2E_REFUND_CHECK, false) >> true
            accountDetailsClient.getAccount(transfer.originalRecipient) >> new Account(
                id: 1L,
                type: AccountDetailsType.Email.name(),
                currency: SiteCurrency.USD
            )
            verificationClient.getCredentialState(profileId, PieceOfEvidenceType.BUSINESS.getApiName()) >> Mono.just(aCredentialStateResult(EvidenceState.NOT_SATISFIED))
        when:
            def result = processor.processInternal(depositEvent, task)
        then:
            1 * refundBackToSender.execute(depositEvent, _, ReceiveOnlyDepositProcessor.ProcessingEventType.UNSUPPORTED_DEPOSIT_FLOW)
            1 * receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), task.getId(), ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER)
            noExceptionThrown()
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    @Unroll
    def "r.INR Feature Charge deposit - #description the balance from #sourceCurrency to #targetCurrency"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.getProfileId()
            def task = aTask()
            balanceClient.isProfileReceiveOnlyEligible(profileId) >> true
            featureServiceClient.isEnabledForProfile(processor.SKIP_AUTO_TRANSFER_FOR_PROFILE, profileId) >> false
            transferClient.findById(_) >> Optional.of(aTransfer(null, sourceCurrency, targetCurrency, profileId, transferAttributes))
        when:
            def result = processor.processInternal(depositEvent, task)
        then:
            0 * profileHandler.getDepositAmountLimits(_)
            0 * receiveOnlyComplianceCheckService.notifyForInvalidAmount(_)
            0 * payoutToLocalAccount.execute(_, _, _)
            0 * autoTransferRepository.existsAutoTransfersByProfileId(profileId)
            refundBackToSenderCallCount * refundBackToSender.execute(depositEvent, _, ReceiveOnlyDepositProcessor.ProcessingEventType.BLACKLISTED_CURRENCY)
            refundBackToSenderCallCount * receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), task.getId(), ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER)
            noExceptionThrown()
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
        where:
            description                          | sourceCurrency   | targetCurrency   | transferAttributes                       | refundBackToSenderCallCount
            "does not auto transfer nor cancels" | SiteCurrency.INR | SiteCurrency.INR | Set.of(featureChargeTransferAttribute()) | 0
            "cancels"                            | SiteCurrency.INR | SiteCurrency.INR | null                                     | 1
            "cancels"                            | SiteCurrency.MYR | SiteCurrency.INR | null                                     | 1
    }

    static aTask() {
        new Task(type: TaskType.RECEIVE_ONLY_DEPOSIT.name(), id: UUID.randomUUID())
    }

    static CredentialStateResponse aCredentialStateResult(EvidenceState state = EvidenceState.VERIFIED) {
        new CredentialStateResponse(state: state.name())
    }
}
