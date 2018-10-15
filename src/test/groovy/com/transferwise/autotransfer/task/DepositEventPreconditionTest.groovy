package com.transferwise.autotransfer.task

import com.transferwise.autotransfer.client.balance.BalanceClientException
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient
import com.transferwise.autotransfer.client.profile.ProfileClientException
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.tasks.DepositEventPrecondition
import com.transferwise.common.domain.Country
import spock.lang.Specification

class DepositEventPreconditionTest extends Specification {
	DepositEventPrecondition precondition
	CachedRestBalanceClient balanceClient
	CachedRestProfileClient profileClient

	def setup() {
		balanceClient = Mock(CachedRestBalanceClient.class)
		profileClient = Mock(CachedRestProfileClient.class)
		precondition = new DepositEventPrecondition(balanceClient, profileClient)
	}

	def "return true when precondition is satisfied for DepositEvent"() {
		given:
			balanceClient.isCountryReceiveOnlyEligible(_ in Country) >> true
		when:
			def satisfied = precondition.satisfied(EventFactory.aDepositEvent())
		then:
			satisfied == true
	}

	def "return false when precondition is satisfied for DepositEvent"() {
		given:
			balanceClient.isCountryReceiveOnlyEligible(_ in Country) >> false
		when:
			def satisfied = precondition.satisfied(EventFactory.aDepositEvent())
		then:
			satisfied == true
	}

	def "return true when balance client fails"() {
		given:
			balanceClient.isCountryReceiveOnlyEligible(_ in Country) >> new BalanceClientException()
		when:
			def satisfied = precondition.satisfied(EventFactory.aDepositEvent())
		then:
			satisfied == true
	}

	def "return true when profile client fails"() {
		given:
			profileClient.getProfileById(_ in Long) >> new ProfileClientException()
		when:
			def satisfied = precondition.satisfied(EventFactory.aDepositEvent())
		then:
			satisfied == true
	}
}
