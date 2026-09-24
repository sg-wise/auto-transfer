package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient
import com.transferwise.deposit.api.vo.DepositAccount
import com.wise.balance.interfaces.command.UpdateAccountCommand
import org.springframework.web.reactive.function.client.WebClientResponseException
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

    def "safe deposit account activation continues after HTTP 422 and skips ineligible accounts"() {
        given:
            Long profileId = 4L
            def accounts = [
                DepositAccount.builder().id(1L).active(false).deprecated(false).build(),
                DepositAccount.builder().id(2L).active(false).deprecated(false).build(),
                DepositAccount.builder().id(3L).active(true).deprecated(false).build(),
                DepositAccount.builder().id(4L).active(false).deprecated(true).build()
            ]
        when:
            mcaDeactivationService.activateMcaWithSafeDepositAccountActivation(profileId)
        then:
            1 * mcaDeactivationService.balanceClient.updateAccount(profileId, { it.active })
            1 * mcaDeactivationService.depositAccountClient.getAccounts(profileId) >> accounts
            1 * mcaDeactivationService.depositAccountClient.activateAccount(profileId, 1L) >> {
                throw WebClientResponseException.create(422, "Unprocessable Entity", null, null, null)
            }
            1 * mcaDeactivationService.depositAccountClient.activateAccount(profileId, 2L)
            0 * mcaDeactivationService.depositAccountClient.activateAccount(_, _)
            noExceptionThrown()
    }

    @Unroll
    def "safe deposit account activation propagates non-422 failure: #failure"() {
        given:
            Long profileId = 4L
            def account = DepositAccount.builder().id(1L).active(false).deprecated(false).build()
        when:
            mcaDeactivationService.activateMcaWithSafeDepositAccountActivation(profileId)
        then:
            1 * mcaDeactivationService.balanceClient.updateAccount(profileId, { it.active })
            1 * mcaDeactivationService.depositAccountClient.getAccounts(profileId) >> [account]
            1 * mcaDeactivationService.depositAccountClient.activateAccount(profileId, 1L) >> { throw failure }
            def actual = thrown(RuntimeException)
            actual.is(failure)
        where:
            failure << [
                WebClientResponseException.create(400, "Bad Request", null, null, null),
                WebClientResponseException.create(500, "Internal Server Error", null, null, null),
                new RuntimeException("Connection failed")
            ]
    }

    def "safe deposit account activation propagates MCA activation failures"() {
        given:
            Long profileId = 4L
            def failure = new RuntimeException("MCA activation failed")
        when:
            mcaDeactivationService.activateMcaWithSafeDepositAccountActivation(profileId)
        then:
            1 * mcaDeactivationService.balanceClient.updateAccount(profileId, _) >> { throw failure }
            0 * mcaDeactivationService.depositAccountClient._
            def actual = thrown(RuntimeException)
            actual.is(failure)
    }

    def "safe deposit account activation propagates account lookup failures"() {
        given:
            Long profileId = 4L
            def failure = new RuntimeException("Account lookup failed")
        when:
            mcaDeactivationService.activateMcaWithSafeDepositAccountActivation(profileId)
        then:
            1 * mcaDeactivationService.balanceClient.updateAccount(profileId, { it.active })
            1 * mcaDeactivationService.depositAccountClient.getAccounts(profileId) >> { throw failure }
            0 * mcaDeactivationService.depositAccountClient.activateAccount(_, _)
            def actual = thrown(RuntimeException)
            actual.is(failure)
    }
}
