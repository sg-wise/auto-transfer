package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.bankdetails.payment.api.command.CreatePaymentReturnCommand
import com.transferwise.bankdetails.payment.api.dto.PaymentReturn
import com.transferwise.bankdetails.payment.api.dto.ReturnReason

import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import static com.github.tomakehurst.wiremock.client.WireMock.*

class CompleteHoldLimitRemediationIntegrationTest extends BaseIntegrationSpec {

    def "Verify that correct tasks are launched when CompleteHoldLimitRemediation is called with remediation method = ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT"() {
        given:
            def recipientId = 22L
            def profileId = 10L
            def reservationId = 1L
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).build())

            def command = CompleteHoldLimitRemediationCommand.builder()
                .method(HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
                .launchpadTaskId(launchpadTask.id)
                .recipientId(recipientId)
                .build()
        when:
            completeHoldLimitRemediation.execute(command)
        then:
            def scheduleTransferTasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null)
            def closeLaunchpadTasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)

            def scheduleTransferTask = scheduleTransferTasks[0]
            def closeLaunchpadTask = closeLaunchpadTasks[0]

            scheduleTransferTask.getId().toString() == UUID.nameUUIDFromBytes(("transfer-from-balance-reservation-" + "complete-hold-limit-remediation" + profileId + reservationId + recipientId).getBytes()).toString()
            closeLaunchpadTask.getId().toString() == UUID.nameUUIDFromBytes(("close-launchpad-task-" + "complete-hold-limit-remediation" + launchpadTask.getId()).getBytes()).toString()

            def transferCommand = jsonConverter.toObject(scheduleTransferTasks[0].getData(), TransferFromBalanceReservationCommand.class)
            def closeLaunchpadTaskCommand = jsonConverter.toObject(closeLaunchpadTasks[0].getData(), CloseLaunchpadTaskCommand.class)

            transferCommand.profileId() == profileId
            transferCommand.balanceReservationId() == reservationId
            transferCommand.recipientId() == recipientId

            closeLaunchpadTaskCommand.launchpadTaskId() == launchpadTask.getId()
            closeLaunchpadTaskCommand.closingReason() == LaunchpadTaskClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT
    }

    def "Verify that correct tasks are launched when CompleteHoldLimitRemediation is called with remediation method = EXCESS_MONEY_ACCOUNT"() {
        given:
            def recipientId = 22L
            def profileId = 10L
            def reservationId = 1L
            launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).build())
            launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId + 1).build())

            def command = CompleteHoldLimitRemediationCommand.builder()
                .method(HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT)
                .profileId(profileId)
                .recipientId(recipientId)
                .build()

            testTasksService.interceptNewTasks {
                it ->
                    {
                        return (it.getType() == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name() || it.getType() == TaskType.CLOSE_LAUNCHPAD_TASK.name())
                    }
            }
        when:
            completeHoldLimitRemediation.execute(command)
        then:
            testTasksService.getInterceptedNewTasks().size() == 4

            testTasksService.getInterceptedNewTasks().stream().filter { it -> it.type == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name() }.toList().size() == 2
            def closeLaunchpadTask = testTasksService.getInterceptedNewTasks().stream().filter { it -> it.type == TaskType.CLOSE_LAUNCHPAD_TASK.name() }.toList()
            closeLaunchpadTask.size() == 2
            closeLaunchpadTask.forEach { task ->
                def closeLaunchpadTaskCommand = jsonConverter.toObject(task.getData(), CloseLaunchpadTaskCommand.class)
                closeLaunchpadTaskCommand.closingReason() == LaunchpadTaskClosingReason.EXCESS_MONEY_ACCOUNT
            }
    }

    def "Verify that correct tasks are launched when CompleteHoldLimitRemediation is called with remediation method = REFUND_TO_SENDER"() {
        given:
            def profileId = 10L
            def reservationId = 1L
            def paymentId = "some-payment-uuid-123"
            def paymentReturnId = "some-payment-return-uuid-123"
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).build())

            def createPaymentReturnCommand = new CreatePaymentReturnCommand(profileId, ReturnReason.REGULATORY, null)
            def paymentReturn = new PaymentReturn(paymentReturnId, paymentId, null, null, null, null)

            wireMockServer.stubFor(delete(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/1")).willReturn(ok()))

            wireMockServer
                .stubFor(
                    post(urlEqualTo("/bank-details-payment/v1/payments/${paymentId}/returns"))
                        .withRequestBody(equalToJson(jsonConverter.fromObject(createPaymentReturnCommand)))
                        .willReturn(
                            ok().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE).withBody(jsonConverter.fromObject(paymentReturn))
                        )
                )

            def completeHoldLimitRemediationCommand = CompleteHoldLimitRemediationCommand.builder()
                .method(HoldLimitRemediationMethod.REFUND_TO_SENDER)
                .launchpadTaskId(launchpadTask.id)
                .depositPaymentId(paymentId)
                .profileId(profileId)
                .build()
        when:
            completeHoldLimitRemediation.execute(completeHoldLimitRemediationCommand)
        then:
            wireMockServer.verify(postRequestedFor(urlEqualTo("/bank-details-payment/v1/payments/${paymentId}/returns")))
            wireMockServer.verify(deleteRequestedFor(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/${reservationId}")))

            def closeLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)

            def closeLaunchpadTaskCommand = jsonConverter.toObject(closeLaunchpadTask[0].getData(), CloseLaunchpadTaskCommand.class)
            closeLaunchpadTaskCommand.launchpadTaskId() == launchpadTask.getId()
            closeLaunchpadTaskCommand.closingReason() == LaunchpadTaskClosingReason.REFUND_TO_SENDER
    }
}
