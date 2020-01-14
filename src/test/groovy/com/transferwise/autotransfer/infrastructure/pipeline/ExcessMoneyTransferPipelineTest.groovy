package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification

class ExcessMoneyTransferPipelineTest extends Specification {

    ExcessMoneyTransferPipeline excessMoneyTransferPipeline

    def setup() {
        excessMoneyTransferPipeline = new ExcessMoneyTransferPipeline()
        excessMoneyTransferPipeline.excessMoneyConditionService = Mock(ExcessMoneyConditionService)
    }

    def "excess money transfer pipeline checks the excess money"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessMoneyTransferPipeline.process(depositEvent, UUID.randomUUID())
        then:
            1 * excessMoneyTransferPipeline.excessMoneyConditionService.getSingaporeExcessMoney(
                    depositEvent.getProfileId(),
                    depositEvent.getAmount().getCurrency(),
                    depositEvent.getAvailableBalancesAfter()) >> new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD)
    }
}
