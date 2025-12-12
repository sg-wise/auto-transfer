package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.ineligibledeposit.IIneligibleDepositChecker
import com.transferwise.autotransfer.ineligibledeposit.IndiaPersonalIneligibleDepositChecker
import com.transferwise.autotransfer.infrastructure.service.RefundTransferService
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import io.micrometer.core.instrument.MeterRegistry
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.TransferFactory.aTransfer

class IneligibleDepositAutoRefundTaskProcessorTest extends Specification {

    IneligibleDepositRefundTaskProcessor processor

    ProfileClient profileClient = Mock()
    TransferClient transferClient = Mock()
    MeterRegistry meterRegistry = Mock()
    RefundTransferService refundTransferService = Mock()
    IIneligibleDepositChecker indiaPersonalIneligibleDepositChecker = Mock(IndiaPersonalIneligibleDepositChecker.class)
    List<IIneligibleDepositChecker> ineligibleDepositCheckers = List.of(indiaPersonalIneligibleDepositChecker)

    def setup() {
        processor = new IneligibleDepositRefundTaskProcessor(transferClient, profileClient, meterRegistry, ineligibleDepositCheckers, refundTransferService)
    }

    def "Refunds deposit transfer if transfer exists and adds tag if exists"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.getProfileId()
            def sourceCurrency = SiteCurrency.USD
            def targetCurrency = SiteCurrency.USD
            def depositTransfer = aTransfer(null, sourceCurrency, targetCurrency)
            transferClient.findById(_) >> Optional.of(depositTransfer)
            profileClient.getProfileById(profileId) >> PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            indiaPersonalIneligibleDepositChecker.handles(_) >> true
            indiaPersonalIneligibleDepositChecker.isIneligibleDepositTransfer(_, _) >> true
        when:
            def result = processor.processInternal(depositEvent, UUID.randomUUID())
        then:
            1 * refundTransferService.addTransferTag(_, _)
            1 * refundTransferService.refundDepositTransfer(depositEvent, depositTransfer, _)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

}
