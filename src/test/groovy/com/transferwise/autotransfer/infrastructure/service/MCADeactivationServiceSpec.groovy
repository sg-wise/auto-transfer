package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.deposit.api.vo.DepositAccount
import com.wise.balance.interfaces.command.UpdateAccountCommand
import spock.lang.Specification
import spock.lang.Unroll

class MCADeactivationServiceSpec extends Specification {
    private MCADeactivationService mcaDeactivationService

    def setup() {
        mcaDeactivationService = new MCADeactivationService(
            Mock(BalanceClient),
            Mock(DepositAccountClient)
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

    @Unroll
    def "activate works as expected"() {
        given:
            def profileId = 4
            def getAccountResponse = List.of(DepositAccount.builder()
                .profileId(profileId)
                .id(2L)
                .active(isActive)
                .deprecated(isDeprecated)
                .build())
        when:
            mcaDeactivationService.activate(profileId)
        then:
            1 * mcaDeactivationService.balanceClient.updateAccount(_, _) >> {
                assert arguments[0] == profileId
                assert arguments[1] instanceof UpdateAccountCommand
                assert arguments[1].active == true
            }
            1 * mcaDeactivationService.depositAccountClient.getAccounts(profileId) >> getAccountResponse
            numberOfActivations * mcaDeactivationService.depositAccountClient.activateAccount(profileId, 2L)
        where:
            isActive | isDeprecated || numberOfActivations
            true     | true         || 0
            true     | false        || 0
            false    | true         || 0
            false    | false        || 1
    }
}
