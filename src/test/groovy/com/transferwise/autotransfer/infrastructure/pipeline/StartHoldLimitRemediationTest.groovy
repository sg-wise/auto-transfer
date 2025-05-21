package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.infrastructure.pipeline.holdlimitexceeded.StartHoldLimitRemediation
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CreateBalanceReservation
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import spock.lang.Specification
import spock.lang.Unroll

class StartHoldLimitRemediationTest extends Specification {

    StartHoldLimitRemediation startHoldLimitRemediation
    AsiaGatewayClient asiaGatewayClient = Mock()
    CreateBalanceReservation createBalanceReservation = Mock()
    TaskDataSerializer taskDataSerializer = Mock()
    ITasksService tasksService = Mock()

    def setup() {
        startHoldLimitRemediation = new StartHoldLimitRemediation(asiaGatewayClient, createBalanceReservation, taskDataSerializer, tasksService)
    }

    def "pipeline works as expected when external account already exists"() {
        given:
            Long profileId = 1L
            Long externalAccountRecipientId = 5L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long transferId = 5L
            Long balanceId = 88L
            Long groupId = 77L
            Long balanceReservationId = 99L
            Long reservationIdempotencyId = 66L
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: externalAccountRecipientId)
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            0 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })
    }

    @Unroll
    def "pipeline works as expected when no external account present"() {
        given:
            Long profileId = 1L
            Long transferId = 3L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long balanceId = 88L
            Long groupId = 77L
            Long balanceReservationId = 99L
            Long reservationIdempotencyId = 66L
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> null
            0 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })    }
}
