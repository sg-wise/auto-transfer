package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.asiagateway.RestAsiaGatewayClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class ExcessMoneyTransferServiceTest extends Specification {
    ExcessMoneyTransferService excessMoneyTransferService;

    def setup() {
        excessMoneyTransferService = new ExcessMoneyTransferService()
        excessMoneyTransferService.excessMoneyConditionService = Mock(ExcessMoneyConditionService)
        excessMoneyTransferService.asiaGatewayClient = Mock(RestAsiaGatewayClient)
    }

    def "excess money transfer returns empty list when no excess money in balances"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
        when:
            def result = excessMoneyTransferService.getExcessMoneyTransferList(profileId, depositCurrency)
        then:
            1 * excessMoneyTransferService.excessMoneyConditionService.getExcessMoneyList(
                    profileId,
                    depositCurrency) >> List.of()
            0 * excessMoneyTransferService.asiaGatewayClient.getExcessMoneyAccount(_)

            result.isEmpty()
    }

    def "excess money transfer service returns list of excess money transfers without recipient"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
        when:
            def result = excessMoneyTransferService.getExcessMoneyTransferList(profileId, depositCurrency)
        then:
            1 * excessMoneyTransferService.excessMoneyConditionService.getExcessMoneyList(
                    profileId,
                    depositCurrency) >>
                    List.of(new ExcessMoney(getDefaultTestRuleForSingapore(),
                            new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD),
                            ProfileFactory.aProfileWithProperties([id: profileId])))
            1 * excessMoneyTransferService.asiaGatewayClient
                    .getExcessMoneyAccount(profileId) >> null

            result.size() == 1
            result.get(0).getExcessMoney().getProfile().getId() == profileId
            result.get(0).getExcessMoney().getExcessAmount().getValue() == BigDecimal.TEN
            result.get(0).getExcessMoney().getExcessAmount().getCurrency() == SiteCurrency.SGD
            result.get(0).getExcessMoney().getTriggeredRule() != null
            result.get(0).getRecipientId() == null
            result.get(0).getExcessMoneyAccount() == null
    }

    def "excess money transfer service returns a list of one excess money transfer"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: 20L,
                    recipientId: 10L)
            MoneyValue excessAmount = new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD)
        when:
            def result = excessMoneyTransferService.getExcessMoneyTransferList(profileId, depositCurrency)
        then:
            1 * excessMoneyTransferService.excessMoneyConditionService.getExcessMoneyList(
                    profileId,
                    depositCurrency) >> List.of(new ExcessMoney(getDefaultTestRuleForSingapore(), excessAmount, ProfileFactory.aProfileWithProperties([id: profileId])))
            1 * excessMoneyTransferService.asiaGatewayClient
                    .getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(
                    userProfileId: 20L,
                    recipientId: 10L)

            result.get(0).getExcessMoney().getProfile().getId() == profileId
            result.get(0).getExcessMoneyAccount() == excessMoneyAccountModel
            result.get(0).getRecipientId() == 10L
            result.get(0).getExcessMoney().getExcessAmount() == excessAmount
    }

    def "excess money transfer service returns a list of excess money transfers"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP

        and:
            MoneyValue excessAmount1 = new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD)
            MoneyValue excessAmount2 = new MoneyValue(BigDecimal.valueOf(100L), SiteCurrency.SGD)
            excessMoneyTransferService.excessMoneyConditionService.getExcessMoneyList(
                    profileId,
                    depositCurrency) >>
                    List.of(new ExcessMoney(getDefaultTestRuleForSingapore(), excessAmount1, ProfileFactory.aProfileWithProperties([id: 100L])),
                            new ExcessMoney(getDefaultTestRuleForSingapore(), excessAmount2, ProfileFactory.aProfileWithProperties([id: 200L])))

        and:
            ExcessMoneyAccountModel excessMoneyAccountModel1 = new ExcessMoneyAccountModel(
                    userProfileId: 100L,
                    recipientId: 11L)
            ExcessMoneyAccountModel excessMoneyAccountModel2 = new ExcessMoneyAccountModel(
                    userProfileId: 200L,
                    recipientId: 22L)

            excessMoneyTransferService.asiaGatewayClient.getExcessMoneyAccount(100L) >> excessMoneyAccountModel1
            excessMoneyTransferService.asiaGatewayClient.getExcessMoneyAccount(200L) >> excessMoneyAccountModel2

        when:
            def result = excessMoneyTransferService.getExcessMoneyTransferList(profileId, depositCurrency)
        then:
            result.size() == 2
            result.get(0).getExcessMoneyAccount() == excessMoneyAccountModel1
            result.get(0).getRecipientId() == 11L
            result.get(0).getExcessMoney().getExcessAmount().getValue() == BigDecimal.TEN
            result.get(0).getExcessMoney().getExcessAmount().getCurrency() == SiteCurrency.SGD
            result.get(0).getExcessMoney().getProfile().getId() == 100L
            result.get(1).getExcessMoneyAccount() == excessMoneyAccountModel2
            result.get(1).getRecipientId() == 22L
            result.get(1).getExcessMoney().getExcessAmount().getValue() == BigDecimal.valueOf(100L)
            result.get(1).getExcessMoney().getExcessAmount().getCurrency() == SiteCurrency.SGD
            result.get(1).getExcessMoney().getProfile().getId() == 200L
    }
}
