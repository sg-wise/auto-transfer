package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.payin.BalanceFundingRequest
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.model.Transfer
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.payin.interfaces.attempt.ResponseStatus
import com.transferwise.tasks.ITasksService
import com.transferwise.transfer.api.RequestStateName
import spock.lang.Specification

class AutoTransferServiceSpec extends Specification {

    private AutoTransferService autoTransferService

    private ITasksService tasksService = Mock()
    private TransferClient transferClient = Mock()
    private PayinServiceClient payinServiceClient = Mock()
    private SessionBalanceFundingToggle sessionBalanceFundingToggle = Mock()
    private ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService = Mock()

    def setup() {
        autoTransferService = new AutoTransferService(tasksService, transferClient, payinServiceClient, sessionBalanceFundingToggle,
            receiveOnlyComplianceCheckService)
    }

    def "resume transfer in NEW state with a payin session present: #hasSession"() {
        given:
            def taskId = UUID.randomUUID()
            def transferId = 123L
            def sessionId = hasSession ? UUID.randomUUID().toString() : null
            def transfer = Transfer.builder().id(transferId).profileId(456L)
                .state(RequestStateName.NEW.name()).payinSessionId(sessionId).build()
        when:
            autoTransferService.resumeTransfer(taskId, transferId)
        then:
            1 * transferClient.findForFunding(transferId) >> Optional.of(transfer)
            1 * payinServiceClient.makePayment(BalanceFundingRequest.builder()
                .transferId(transferId)
                .profileId(transfer.profileId)
                .payinSessionId(sessionId)
                .build()) >> Optional.of(PaymentAttemptResponse.builder()
                .status(ResponseStatus.COMPLETED)
                .build())
            1 * receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(transfer.profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), taskId, ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER)
        where:
            hasSession << [true, false]
    }

    def "resume transfer funds through the payin session when session funding is enabled"() {
        given:
            def taskId = UUID.randomUUID()
            def transferId = 123L
            def sessionId = UUID.randomUUID().toString()
            def transfer = Transfer.builder().id(transferId).profileId(456L)
                .state(RequestStateName.NEW.name()).payinSessionId(sessionId).build()
        when:
            autoTransferService.resumeTransfer(taskId, transferId)
        then:
            1 * transferClient.findForFunding(transferId) >> Optional.of(transfer)
            1 * sessionBalanceFundingToggle.isEnabled(transfer.profileId) >> true
            1 * payinServiceClient.processBalancePayin(BalanceFundingRequest.builder()
                .transferId(transferId)
                .profileId(transfer.profileId)
                .payinSessionId(sessionId)
                .build())
            0 * payinServiceClient.makePayment(_)
            1 * receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(transfer.profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), taskId, ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER)
    }
}
