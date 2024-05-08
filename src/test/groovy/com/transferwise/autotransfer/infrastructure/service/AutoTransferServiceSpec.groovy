package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.payin.interfaces.attempt.ResponseStatus
import com.transferwise.tasks.ITasksService
import com.transferwise.transfer.api.RequestStateName
import spock.lang.Specification

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto

class AutoTransferServiceSpec extends Specification {

    private AutoTransferService autoTransferService

    private ITasksService tasksService = Mock()
    private JsonConverter jsonConverter = Mock()
    private TransferClient transferClient = Mock()
    private PayinServiceClient payinServiceClient = Mock()

    def setup() {
        autoTransferService = new AutoTransferService(tasksService, jsonConverter, transferClient, payinServiceClient)
    }

    def "resume transfer works for transfers in NEW state"() {
        given:
            def transferId = 123L
        when:
            autoTransferService.resumeTransfer(transferId)
        then:
            1 * transferClient.findById(transferId) >> Optional.of(aTransferDto(transferId, RequestStateName.NEW))
            1 * payinServiceClient.makePayment(transferId) >> Optional.of(PaymentAttemptResponse.builder()
                .status(ResponseStatus.COMPLETED)
                .build())
    }

    def "resume transfer throws an error for transfers not in NEW state"() {
        given:
            def transferId = 123L
        when:
            autoTransferService.resumeTransfer(transferId)
        then:
            1 * transferClient.findById(transferId) >> Optional.of(aTransferDto(transferId, RequestStateName.RECEIVED))
            0 * payinServiceClient.makePayment(transferId)
            thrown(IllegalArgumentException)
    }
}
