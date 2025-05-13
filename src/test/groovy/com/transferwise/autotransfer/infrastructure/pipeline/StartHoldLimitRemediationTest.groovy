package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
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
    ITasksService tasksService = Mock()
    TaskDataSerializer taskDataSerializer = Mock()

    def setup() {
        startHoldLimitRemediation = new StartHoldLimitRemediation(asiaGatewayClient, taskDataSerializer, tasksService)
    }

    def "pipeline works as expected when external account already exists"() {
        given:
            Long profileId = 1L
            Long externalAccountRecipientId = 5L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long transferId = 5L
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, false)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: externalAccountRecipientId)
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
            boolean shouldCreateBalanceReservation = makeBalanceReservation
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, shouldCreateBalanceReservation)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> null
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })
        where:
            makeBalanceReservation << [true, false]
    }

}
