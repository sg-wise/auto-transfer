package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.payin.interfaces.attempt.ResponseStatus
import com.transferwise.tasks.ITasksService
import com.transferwise.transfer.api.RequestStateName
import spock.lang.Specification

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto

class AutoTransferServiceSpec extends Specification {

    private AutoTransferService autoTransferService

    private ITasksService tasksService = Mock()
    private TransferClient transferClient = Mock()
    private PayinServiceClient payinServiceClient = Mock()
    private ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService = Mock()

    def setup() {
        autoTransferService = new AutoTransferService(tasksService, transferClient, payinServiceClient, receiveOnlyComplianceCheckService)
    }

    def "resume transfer works for transfers in NEW state"() {
        given:
            def taskId = UUID.randomUUID()
            def transferId = 123L
            def transfer = aTransferDto(transferId, RequestStateName.NEW, null, 123L)
        when:
            autoTransferService.resumeTransfer(taskId, transferId)
        then:
            1 * transferClient.findById(transferId) >> Optional.of(transfer)
            1 * payinServiceClient.makePayment(transferId) >> Optional.of(PaymentAttemptResponse.builder()
                .status(ResponseStatus.COMPLETED)
                .build())
            1 * receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(transfer.profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), taskId, ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER)
    }
}
