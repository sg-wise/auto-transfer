package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.integration.common.AccountTestBuilder
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import org.springframework.beans.factory.annotation.Autowired

class ExcessMoneyTransferServiceIntegrationTest extends BaseIntegrationSpec {
    @Autowired
    private ITasksService tasksService
    private ExcessMoneyTransferService excessMoneyTransferService

    def setup() {
        excessMoneyTransferService = new ExcessMoneyTransferService()
        excessMoneyTransferService.getExcessMoney = Mock(GetExcessMoney)
        excessMoneyTransferService.asiaGatewayClient = Mock(AsiaGatewayClient)
        excessMoneyTransferService.accountDetailsClient = Mock(AccountDetailsClient)
        excessMoneyTransferService.taskDataSerializer = Mock(TaskDataSerializer)
        excessMoneyTransferService.tasksService = tasksService
    }

    def "EXCESS_MONEY_TRANSFER task scheduled successfully"() {
        given:
            def profileId = 5L
            def recipientId = 6L
            def currency = SiteCurrency.SGD

            1 * excessMoneyTransferService.accountDetailsClient.getAccount(recipientId) >> AccountTestBuilder.anAccount(recipientId).withCurrency(currency).build()
        when:
            excessMoneyTransferService.scheduleExcessMoneyTransferTask(profileId, recipientId)
        then:
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_TRANSFER.name(), null, 5)
    }
}
