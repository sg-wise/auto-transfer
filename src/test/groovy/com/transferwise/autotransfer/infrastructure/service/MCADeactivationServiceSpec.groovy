package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.wise.balance.interfaces.command.UpdateAccountCommand
import spock.lang.Specification;

class MCADeactivationServiceSpec extends Specification {
	private MCADeactivationService mcaDeactivationService

	def setup() {
		mcaDeactivationService = new MCADeactivationService(
				Mock(BalanceClient)
		)
	}

	def "deactivate works as expected"() {
		given:
			def profileId = 4
		when:
			mcaDeactivationService.deactivate(profileId)
		then:
			1 * mcaDeactivationService.balanceClient.updateAccount(_, _) >> {
				assert arguments[0] == profileId
				assert arguments[1] instanceof UpdateAccountCommand
				assert arguments[1].active == false
			}
	}

	def "activate works as expected"() {
		given:
			def profileId = 4
		when:
			mcaDeactivationService.activate(profileId)
		then:
			1 * mcaDeactivationService.balanceClient.updateAccount(_, _) >> {
				assert arguments[0] == profileId
				assert arguments[1] instanceof UpdateAccountCommand
				assert arguments[1].active == true
			}

	}
}
