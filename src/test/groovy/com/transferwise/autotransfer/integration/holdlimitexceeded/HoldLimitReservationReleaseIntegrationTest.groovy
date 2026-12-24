package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand.ReleaseReason.ADDRESS_CHANGE
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT
import static org.mockito.ArgumentMatchers.*
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static org.mockito.Mockito.when

class HoldLimitReservationReleaseIntegrationTest extends BaseIntegrationSpec {

    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def cleanup() {
        holdLimitBreachRepository.deleteAll()
    }

    def "should process HoldLimitReservationReleaseCommand with ADDRESS_CHANGE and release all reservations"() {
        given: "a profile with open tasks"
            def profileId = 123L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.GB])
            def task1 = HoldLimitBreach.builder().profileId(profileId).balanceReservationId(456L).build()
            def task2 = HoldLimitBreach.builder().profileId(profileId).balanceReservationId(789L).build()
            holdLimitBreachRepository.save(task1)
            holdLimitBreachRepository.save(task2)
        and: "mock setup"
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.GBP, 456L))
                .when(balanceClient).getBalanceReservation(456L)
            doReturn(BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.GBP, 789L))
                .when(balanceClient).getBalanceReservation(789L)
            wireMockServer.stubFor(delete(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/456")).willReturn(ok()))
            wireMockServer.stubFor(delete(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/789")).willReturn(ok()))
        when: "processing a command with ADDRESS_CHANGE reason"
            def command = new HoldLimitReservationReleaseCommand(profileId, ADDRESS_CHANGE)
            holdLimitReservationRelease.execute(command)
        then: "all reservations are released"
            wireMockServer.verify(deleteRequestedFor(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/456")))
            wireMockServer.verify(deleteRequestedFor(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/789")))
            verify(taskServiceClient, times(2)).saveTask(any())
    }

    def "should process HoldLimitReservationReleaseCommand with BELOW_HOLD_LIMIT and release first task when second task causes breach"() {
        given: "a profile with two open tasks"
            def profileId = 125L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY])
            def task1 = HoldLimitBreach.builder().profileId(profileId).balanceReservationId(111L).build()
            def task2 = HoldLimitBreach.builder().profileId(profileId).balanceReservationId(222L).build()
            holdLimitBreachRepository.save(task1)
            holdLimitBreachRepository.save(task2)
        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            when(balanceClient.getBalanceReservation(111L))
                .thenReturn(BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(200), SiteCurrency.USD, 111L))
            when(balanceClient.getBalanceReservation(222L))
                .thenReturn(BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(2000), SiteCurrency.USD, 222L))
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(19700L), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
            rateClient.addRate(SiteCurrency.USD, SiteCurrency.MYR, 1.0)
            wireMockServer.stubFor(delete(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/111")).willReturn(ok()))
        when:
            def command = new HoldLimitReservationReleaseCommand(profileId, BELOW_HOLD_LIMIT)
            holdLimitReservationRelease.execute(command)
        then:
            wireMockServer.verify(deleteRequestedFor(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/111")))
            verify(taskServiceClient, times(1)).saveTask(any())
    }

    def "closes hold limit breach when reservation was already completed"() {
        given:
            def profileId = 126L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.GB])
            def breach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(456L).build())
            doReturn(profile).when(profileClient).getProfileById(profileId)
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.GBP, 456L)
            reservation.state = 'COMPLETED'
            doReturn(reservation).when(balanceClient).getBalanceReservation(456L)
        when:
            holdLimitReservationRelease.execute(new HoldLimitReservationReleaseCommand(profileId, ADDRESS_CHANGE))
        then:
            holdLimitBreachRepository.findById(breach.id).orElseThrow().closedAt != null
            wireMockServer.verify(0, deleteRequestedFor(urlEqualTo("/balance-backoffice/v1/profiles/${profileId}/reservations/456")))
            holdLimitBreachRepository.findById(breach.id).orElseThrow().closingReason == HoldLimitBreachClosingReason.RESERVATION_RELEASED
            verify(taskServiceClient, times(1)).saveTask(any())
    }


}
