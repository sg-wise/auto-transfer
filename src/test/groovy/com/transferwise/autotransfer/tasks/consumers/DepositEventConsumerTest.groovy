package com.transferwise.autotransfer.tasks.consumers

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class DepositEventConsumerTest extends Specification {

    ExcessMoneyConditionService excessMoneyConditionService = Mock(ExcessMoneyConditionService)

    def "test filterAndTransform works correctly"() {
        given:
            DepositEvent event = EventFactory.aDepositEvent()
            event.setProfileId(10L)
            excessMoneyConditionService.getExcessMoney(event.getProfileId(), event.getTarget().getAmount().getCurrency()) >> excessMoneyResponse
        expect:
            DepositEventConsumer consumer = new DepositEventConsumer(excessMoneyConditionService)
            consumer.profileHasExcessMoney(event.getProfileId(), event.getTarget().getAmount().getCurrency()) == result
        where:
            excessMoneyResponse                                                                                                                                                                                                  || result
            Optional.empty()                                                                                                                                                                                                     || false
            Optional.of(new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: 10L]))) || true
    }
}
