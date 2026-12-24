package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseHoldLimitBreachTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.bankdetails.payment.api.command.CreatePaymentReturnCommand
import com.transferwise.bankdetails.payment.api.dto.PaymentReturn
import com.transferwise.bankdetails.payment.api.dto.ReturnReason
import com.transferwise.fx.payment.SiteCurrency

import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import static com.github.tomakehurst.wiremock.client.WireMock.*
import static org.mockito.Mockito.doReturn

class CompleteHoldLimitRemediationIntegrationTest extends BaseIntegrationSpec {

    def "Verify that correct tasks are launched when CompleteHoldLimitRemediation is called with remediation method = ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT"() {
        given:
            def recipientId = 22L
            def profileId = 10L
            def reservationId = 1L
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).build())

            def command = CompleteHoldLimitRemediationCommand.builder()
                .method(HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
                .launchpadTaskId(holdLimitBreach.id)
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
            testTasksService.getInterceptedNewTasks().size() == 2

            def scheduleTransferTask = testTasksService.getInterceptedNewTasks().find { it.type == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name() }
            def closeHoldLimitBreachTask = testTasksService.getInterceptedNewTasks().find { it.type == TaskType.CLOSE_LAUNCHPAD_TASK.name() }

            scheduleTransferTask.getTaskId().toString() == UUID.nameUUIDFromBytes(("transfer-from-balance-reservation-" + "complete-hold-limit-remediation" + profileId + reservationId + recipientId).getBytes()).toString()
            closeHoldLimitBreachTask.getTaskId().toString() == UUID.nameUUIDFromBytes(("close-launchpad-task-" + "complete-hold-limit-remediation" + holdLimitBreach.getId()).getBytes()).toString()

            def transferCommand = jsonConverter.toObject(scheduleTransferTask.getData(), TransferFromBalanceReservationCommand.class)
            def closeHoldLimitBreachTaskCommand = jsonConverter.toObject(closeHoldLimitBreachTask.getData(), CloseHoldLimitBreachTaskCommand.class)

            transferCommand.profileId() == profileId
            transferCommand.balanceReservationId() == reservationId
            transferCommand.recipientId() == recipientId

            closeHoldLimitBreachTaskCommand.launchpadTaskId() == holdLimitBreach.getId()
            closeHoldLimitBreachTaskCommand.closingReason() == HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT
    }

    def "Verify that correct tasks are launched when CompleteHoldLimitRemediation is called with remediation method = EXCESS_MONEY_ACCOUNT"() {
        given:
            def recipientId = 22L
            def profileId = 10L
            def reservationId = 1L
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).build())
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId + 1).build())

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
            def closeHoldLimitBreachTask = testTasksService.getInterceptedNewTasks().stream().filter { it -> it.type == TaskType.CLOSE_LAUNCHPAD_TASK.name() }.toList()
            closeHoldLimitBreachTask.size() == 2
            closeHoldLimitBreachTask.forEach { task ->
                def closeLaunchpadTaskCommand = jsonConverter.toObject(task.getData(), CloseHoldLimitBreachTaskCommand.class)
                closeLaunchpadTaskCommand.closingReason() == HoldLimitBreachClosingReason.EXCESS_MONEY_ACCOUNT
            }
    }

    def "Verify that correct tasks are launched when CompleteHoldLimitRemediation is called with remediation method = REFUND_TO_SENDER"() {
        given:
            def profileId = 10L
            def reservationId = 1L
            def paymentId = "some-payment-uuid-123"
            def paymentReturnId = "some-payment-return-uuid-123"
            doReturn(BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.MYR, reservationId))
                .when(balanceClient).getBalanceReservation(reservationId)
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).build())

            def createPaymentReturnCommand = new CreatePaymentReturnCommand(profileId, ReturnReason.REGULATORY, null)
            def paymentReturn = new PaymentReturn(paymentReturnId, paymentId, null, null, null, null)

            wireMockServer.stubFor(delete(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/${reservationId}")).willReturn(ok()))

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
                .launchpadTaskId(holdLimitBreach.getId())
                .depositPaymentId(paymentId)
                .profileId(profileId)
                .build()

            testTasksService.interceptNewTasks {
                it -> it.getType() == TaskType.CLOSE_LAUNCHPAD_TASK.name()
            }
        when:
            completeHoldLimitRemediation.execute(completeHoldLimitRemediationCommand)
        then:
            wireMockServer.verify(postRequestedFor(urlEqualTo("/bank-details-payment/v1/payments/${paymentId}/returns")))
            wireMockServer.verify(deleteRequestedFor(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/${reservationId}")))

            testTasksService.getInterceptedNewTasks().size() == 1

            def interceptedTask = testTasksService.getInterceptedNewTasks()[0]
            interceptedTask.getTaskId().toString() == UUID.nameUUIDFromBytes(("close-launchpad-task-" + "complete-hold-limit-remediation" + holdLimitBreach.getId()).getBytes()).toString()

            def closeHoldLimitBreachTaskCommand = jsonConverter.toObject(interceptedTask.getData(), CloseHoldLimitBreachTaskCommand.class)
            closeHoldLimitBreachTaskCommand.launchpadTaskId() == holdLimitBreach.getId()
            closeHoldLimitBreachTaskCommand.closingReason() == HoldLimitBreachClosingReason.REFUND_TO_SENDER
    }

    def "refund to sender skips payment return when reservation was already completed"() {
        given:
            def profileId = 11L
            def reservationId = 2L
            def paymentId = "completed-reservation-payment"
            def breach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).build())
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.MYR, reservationId)
            reservation.state = 'COMPLETED'
            doReturn(reservation).when(balanceClient).getBalanceReservation(reservationId)
            def command = CompleteHoldLimitRemediationCommand.builder()
                .method(HoldLimitRemediationMethod.REFUND_TO_SENDER)
                .launchpadTaskId(breach.id)
                .depositPaymentId(paymentId)
                .profileId(profileId)
                .build()
        when:
            completeHoldLimitRemediation.execute(command)
        then:
            wireMockServer.verify(0, deleteRequestedFor(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/${reservationId}")))
            wireMockServer.verify(0, postRequestedFor(urlEqualTo("/bank-details-payment/v1/payments/${paymentId}/returns")))
    }
}
