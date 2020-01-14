package com.transferwise.autotransfer.tasks

import com.transferwise.autotransfer.client.balance.BalanceClientException
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification


class DepositEventTaskIdentifierTest extends Specification {
	DepositEventTaskIdentifier precondition
	CachedRestBalanceClient balanceClient
	ExcessMoneyConditionService excessMoneyConditionService

	def setup() {
		balanceClient = Mock(CachedRestBalanceClient.class)
		excessMoneyConditionService = Mock(ExcessMoneyConditionService.class)
		precondition = new DepositEventTaskIdentifier(balanceClient, excessMoneyConditionService)
	}

	def "return RECEIVE_ONLY_DEPOSIT_TRANSACTION when precondition is satisfied for DepositEvent"() {
		given:
			excessMoneyConditionService.getSingaporeExcessMoney(*_) >> new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD)
			balanceClient.isProfileReceiveOnlyEligible(_) >> true
		when:
			def taskType = precondition.getTaskType(EventFactory.aDepositEvent())
		then:
			taskType == TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION
	}

	def "return NONE when precondition is not satisfied for DepositEvent"() {
		given:
			excessMoneyConditionService.getSingaporeExcessMoney(*_) >> new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD)
			balanceClient.isProfileReceiveOnlyEligible(_) >> false
		when:
			def taskType = precondition.getTaskType(EventFactory.aDepositEvent())
		then:
			taskType == TaskType.NONE
	}

	def "return RECEIVE_ONLY_DEPOSIT_TRANSACTION when balance client fails"() {
		given:
			excessMoneyConditionService.getSingaporeExcessMoney(*_) >> new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD)
			balanceClient.isProfileReceiveOnlyEligible(_) >> new BalanceClientException(null)
		when:
			def taskType = precondition.getTaskType(EventFactory.aDepositEvent())
		then:
			taskType == TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION
	}

	def "return EXCESS_MONEY_TRANSFER for Singapore profiles"() {
		given:
			excessMoneyConditionService.getSingaporeExcessMoney(*_) >> new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD)
		when:
			def taskType = precondition.getTaskType(EventFactory.aDepositEvent())
		then:
			taskType == TaskType.EXCESS_MONEY_TRANSFER
	}

}
