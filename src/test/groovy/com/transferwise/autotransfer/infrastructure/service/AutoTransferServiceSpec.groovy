package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.payin.BalanceFundingRequest
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.payin.interfaces.attempt.ResponseStatus
import com.transferwise.tasks.ITasksService
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.autotransfer.model.Transfer
import spock.lang.Specification


class AutoTransferServiceSpec extends Specification {

    private AutoTransferService autoTransferService

    private ITasksService tasksService = Mock()
    private TransferClient transferClient = Mock()
    private PayinServiceClient payinServiceClient = Mock()
    private ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService = Mock()

    def setup() {
        autoTransferService = new AutoTransferService(tasksService, transferClient, payinServiceClient, receiveOnlyComplianceCheckService)
    }

    def "resume transfer in NEW state with a payin session present: #hasSession"() {
        given:
            def taskId = UUID.randomUUID()
            def transferId = 123L
            def profileId = 456L
            def sessionId = hasSession ? UUID.randomUUID().toString() : null
            def transfer = Transfer.builder().id(transferId).profileId(profileId)
                .state(RequestStateName.NEW.name()).payinSessionId(sessionId).build()
        when:
            autoTransferService.resumeTransfer(taskId, transferId)
        then:
            1 * transferClient.findForFunding(transferId) >> Optional.of(transfer)
            1 * payinServiceClient.makePayment(BalanceFundingRequest.builder()
                .transferId(transferId)
                .profileId(profileId)
                .payinSessionId(sessionId)
                .build()) >> Optional.of(PaymentAttemptResponse.builder()
                .status(ResponseStatus.COMPLETED)
                .build())
            1 * receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), taskId, ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER)
        where:
            hasSession << [true, false]
    }
}
