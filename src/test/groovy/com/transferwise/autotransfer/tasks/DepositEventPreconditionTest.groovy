package com.transferwise.autotransfer.tasks

import com.transferwise.autotransfer.client.balance.BalanceClientException
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient
import com.transferwise.autotransfer.factory.EventFactory
import spock.lang.Specification

class DepositEventPreconditionTest extends Specification {
	DepositEventPrecondition precondition
	CachedRestBalanceClient balanceClient

	def setup() {
		balanceClient = Mock(CachedRestBalanceClient.class)
		precondition = new DepositEventPrecondition(balanceClient)
	}

	def "return true when precondition is satisfied for DepositEvent"() {
		given:
			balanceClient.isProfileReceiveOnlyEligible(_) >> true
		when:
			def satisfied = precondition.satisfied(EventFactory.aDepositEvent())
		then:
			satisfied == true
	}

	def "return false when precondition is not satisfied for DepositEvent"() {
		given:
			balanceClient.isProfileReceiveOnlyEligible(_) >> false
		when:
			def satisfied = precondition.satisfied(EventFactory.aDepositEvent())
		then:
			satisfied == false
	}

	def "return true when balance client fails"() {
		given:
			balanceClient.isProfileReceiveOnlyEligible(_) >> new BalanceClientException(null)
		when:
			def satisfied = precondition.satisfied(EventFactory.aDepositEvent())
		then:
			satisfied == true
	}

}
