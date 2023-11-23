package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.inrorchestrator.client.InrOrchestratorClient
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferDto
import io.micrometer.core.instrument.MeterRegistry
import spock.lang.Specification
import spock.lang.Unroll

class ReceiveOnlyDepositTaskProcessorTest extends Specification {

    ReceiveOnlyDepositTaskProcessor processor

    BalanceClient balanceClient = Mock()
    ReceiveOnlyDepositAutoTransferProcessor payoutToLocalAccount = Mock()
    ReceiveOnlyDepositRefundProcessor refundBackToSender = Mock()
    ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService = Mock()
    TransferClient transferClient = Mock()
    JsonConverter jsonConverter = Mock()
    MeterRegistry meterRegistry = Mock()
    AutoTransferRepository autoTransferRepository = Mock()
    FeatureServiceClient featureServiceClient = Mock()
    NotificationService notificationService = Mock()
    InrOrchestratorClient inrOrchestratorClient = Mock()

    def setup() {
        processor = new ReceiveOnlyDepositTaskProcessor(balanceClient, payoutToLocalAccount, refundBackToSender, receiveOnlyComplianceCheckService,
        transferClient, jsonConverter, meterRegistry, autoTransferRepository, featureServiceClient, notificationService, inrOrchestratorClient)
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
            0 * inrOrchestratorClient.getAmountLimits(targetCurrency)
            1 * refundBackToSender.execute(depositEvent, _, ReceiveOnlyDepositProcessor.ProcessingEventType.CANCEL_DEPOSIT)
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

    static aTask() {
        new Task(type: TaskType.RECEIVE_ONLY_DEPOSIT.name(), id: UUID.randomUUID())
    }

    static aTransfer(String quoteId = "quote-1", sourceCcy = SiteCurrency.GBP.name(), targetCcy = SiteCurrency.USD.name(), targetAccount = 1L) {
        new TransferDto(
            id: 1,
            sourceCurrency: sourceCcy,
            targetCurrency: targetCcy,
            invoiceValue: 123.45,
            targetValue: 123.45,
            state: RequestStateName.TRANSFERRED,
            profileId: targetAccount,
            attributes: null,
            quoteUuid: quoteId
        )
    }
}
