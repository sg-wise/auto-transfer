package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.asiagateway.RestAsiaGatewayClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.TaskDataSerializer
import com.transferwise.tasks.TasksService
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class ExcessMoneyTransferServiceTest extends Specification {
    ExcessMoneyTransferService excessMoneyTransferService

    def setup() {
        excessMoneyTransferService = new ExcessMoneyTransferService()
        excessMoneyTransferService.getExcessMoney = Mock(GetExcessMoney)
        excessMoneyTransferService.asiaGatewayClient = Mock(RestAsiaGatewayClient)
        excessMoneyTransferService.accountDetailsClient = Mock(AccountDetailsClient)
        excessMoneyTransferService.taskDataSerializer = Mock(TaskDataSerializer)
        excessMoneyTransferService.tasksService = Mock(TasksService)
    }

    def "excess money transfer returns empty optional when no excess money in balances"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
        when:
            def result = excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency)
        then:
            1 * excessMoneyTransferService.getExcessMoney.execute(
                profileId,
                depositCurrency) >> Optional.empty()
            0 * excessMoneyTransferService.asiaGatewayClient.getExcessMoneyAccount(_)

            result.isEmpty()
    }

    def "excess money transfer service returns optional of excess money transfers without recipient"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
        when:
            def result = excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency)
        then:
            1 * excessMoneyTransferService.getExcessMoney.execute(
                profileId,
                depositCurrency) >>
                Optional.of(new ExcessMoney(getDefaultTestRuleForSingapore(),
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD),
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD),
                    ProfileFactory.aProfileWithProperties([id: profileId])))
            1 * excessMoneyTransferService.asiaGatewayClient
                .getExcessMoneyAccount(profileId) >> null

            result.get().getExcessMoney().getProfile().getId() == profileId
            result.get().getExcessMoney().getExcessAmount().getValue() == BigDecimal.TEN
            result.get().getExcessMoney().getExcessAmount().getCurrency() == SiteCurrency.SGD
            result.get().getExcessMoney().getTriggeredRule() != null
            result.get().getRecipientId() == null
            result.get().getExcessMoneyAccount() == null
    }

    def "excess money transfer service returns an optional of one excess money transfer"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: 20L,
                recipientId: 10L)
            MoneyValue excessAmount = new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD)
            MoneyValue excessAmountInLimitCurrency = new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD)
        when:
            def result = excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency)
        then:
            1 * excessMoneyTransferService.getExcessMoney.execute(
                profileId,
                depositCurrency) >> Optional.of(new ExcessMoney(getDefaultTestRuleForSingapore(), excessAmount, excessAmountInLimitCurrency, ProfileFactory.aProfileWithProperties([id: profileId])))
            1 * excessMoneyTransferService.asiaGatewayClient
                .getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(
                userProfileId: 20L,
                recipientId: 10L)

            result.get().getExcessMoney().getProfile().getId() == profileId
            result.get().getExcessMoneyAccount() == excessMoneyAccountModel
            result.get().getRecipientId() == 10L
            result.get().getExcessMoney().getExcessAmount() == excessAmount
    }

}
