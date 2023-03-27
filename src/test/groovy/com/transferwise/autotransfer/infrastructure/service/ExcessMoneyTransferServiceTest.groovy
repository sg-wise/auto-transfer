package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.asiagateway.RestAsiaGatewayClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.event.v2.DepositEvent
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

    def "excess money transfer service skips profiles without excess money"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessMoneyTransferService.getExcessMoneyTransfer(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency())
        then:
            1 * excessMoneyTransferService.excessMoneyConditionService.getExcessMoney(
                    depositEvent.getProfileId(),
                    depositEvent.getTarget().getAmount().getCurrency()) >> Optional.empty()
            0 * excessMoneyTransferService.asiaGatewayClient.getExcessMoneyAccount(_)
    }

    def "excess money transfer service throws exception when excess money without recipient"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessMoneyTransferService.getExcessMoneyTransfer(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency())
        then:
            1 * excessMoneyTransferService.excessMoneyConditionService.getExcessMoney(
                    depositEvent.getProfileId(),
                    depositEvent.getTarget().getAmount().getCurrency()) >> Optional.of(new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD)))
            1 * excessMoneyTransferService.asiaGatewayClient
                    .getExcessMoneyAccount(depositEvent.getProfileId()) >> new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: null)
            thrown(MissingExcessMoneyRecipientException)
    }

    def "excess money transfer service returns the excess money transfer"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: 10L)
            MoneyValue excessAmount = new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD)
        when:
            ExcessMoneyTransfer excessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency())
        then:
            1 * excessMoneyTransferService.excessMoneyConditionService.getExcessMoney(
                    depositEvent.getProfileId(),
                    depositEvent.getTarget().getAmount().getCurrency()) >> Optional.of(new ExcessMoney(getDefaultTestRuleForSingapore(), excessAmount))
            1 * excessMoneyTransferService.asiaGatewayClient
                    .getExcessMoneyAccount(depositEvent.getProfileId()) >> new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: 10L)
            excessMoneyTransfer.getExcessMoneyAccount() == excessMoneyAccountModel
            excessMoneyTransfer.getRecipientId() == 10L
            excessMoneyTransfer.getExcessMoney().excessAmount == excessAmount
    }

}
