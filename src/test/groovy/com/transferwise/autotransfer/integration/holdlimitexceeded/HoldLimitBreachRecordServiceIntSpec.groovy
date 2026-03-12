package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.fx.payment.SiteCurrency
import com.wise.service.task.interfaces.Money

import java.time.temporal.ChronoUnit
import spock.lang.Unroll

class HoldLimitBreachRecordServiceIntSpec extends BaseIntegrationSpec {

    private HoldLimitBreachRecordService holdLimitBreachRecordService

    def setup() {
        holdLimitBreachRecordService = new HoldLimitBreachRecordService(holdLimitBreachRepository)
    }

    @Unroll
    def "createHoldLimitBreachEntry works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = reservationId
            Money holdLimitBreachTaskAmount = holdLimitBreachMoney
        when:
            def addedHoldLimitBreach = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachTaskAmount)
        then:
            var holdLimitBreach = holdLimitBreachRepository.findHoldLimitBreachById(addedHoldLimitBreach.getId())
            holdLimitBreach.id == addedHoldLimitBreach.getId()
            holdLimitBreach.profileId == addedHoldLimitBreach.getProfileId()
            holdLimitBreach.balanceReservationId == addedHoldLimitBreach.getBalanceReservationId()
            holdLimitBreach.createdAt == holdLimitBreach.updatedAt
            holdLimitBreach.createdAt.truncatedTo(ChronoUnit.MILLIS) == addedHoldLimitBreach.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            holdLimitBreach.closedAt == null
            holdLimitBreach.currency == holdLimitBreachTaskAmount?.getCurrency()?.name()
            holdLimitBreach.amount == holdLimitBreachTaskAmount?.getAmount()
        where:
            reservationId | holdLimitBreachMoney
            3L            | new Money(SiteCurrency.MYR, BigDecimal.TEN)
            null          | new Money(SiteCurrency.MYR, BigDecimal.TEN)
            3L            | null
    }

    @Unroll
    def "markHoldLimitBreachAsClosed works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = reservationId
        when:
            def addedHoldLimitBreach = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, new Money(SiteCurrency.MYR, BigDecimal.TEN))
            def closedHoldLimitBreach = holdLimitBreachRecordService.markHoldLimitBreachAsClosed(addedHoldLimitBreach.getId(), closingReason)
        then:
            var holdLimitBreachTask = holdLimitBreachRepository.findHoldLimitBreachById(addedHoldLimitBreach.getId())
            holdLimitBreachTask.id == addedHoldLimitBreach.getId()
            holdLimitBreachTask.id == closedHoldLimitBreach.getId()
            holdLimitBreachTask.profileId == addedHoldLimitBreach.getProfileId()
            holdLimitBreachTask.profileId == closedHoldLimitBreach.getProfileId()
            holdLimitBreachTask.balanceReservationId == addedHoldLimitBreach.getBalanceReservationId()
            holdLimitBreachTask.balanceReservationId == closedHoldLimitBreach.getBalanceReservationId()
            holdLimitBreachTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == addedHoldLimitBreach.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            holdLimitBreachTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == closedHoldLimitBreach.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            holdLimitBreachTask.updatedAt.truncatedTo(ChronoUnit.MILLIS) != addedHoldLimitBreach.getUpdatedAt().truncatedTo(ChronoUnit.MILLIS)
            holdLimitBreachTask.updatedAt.truncatedTo(ChronoUnit.MILLIS) == closedHoldLimitBreach.getUpdatedAt().truncatedTo(ChronoUnit.MILLIS)
            addedHoldLimitBreach.closedAt == null
            closedHoldLimitBreach.closingReason == closingReason
            holdLimitBreachTask.closedAt.truncatedTo(ChronoUnit.MILLIS) == closedHoldLimitBreach.getClosedAt().truncatedTo(ChronoUnit.MILLIS)
        where:
            reservationId | closingReason
            3L            | null
            null          | HoldLimitBreachClosingReason.REFUND_TO_SENDER
            3L            | HoldLimitBreachClosingReason.REFUND_TO_SENDER
            null          | null
    }

    def "getAllOpenHoldLimitBreachForProfileId works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId1 = 3L
            Long balanceReservationId2 = 6L
        when:
            def addedHoldLimitBreachId1 = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId1, new Money(SiteCurrency.MYR, BigDecimal.TEN))
            def addedHoldLimitBreachId2 = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId2, new Money(SiteCurrency.MYR, BigDecimal.TEN))
            def closedHoldLimitBreach1 = holdLimitBreachRecordService.markHoldLimitBreachAsClosed(addedHoldLimitBreachId1.getId(), null)
        then:
            var holdLimitBreaches = holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId)
            holdLimitBreaches.size() == 1
            holdLimitBreaches.get(0).getId() == addedHoldLimitBreachId2.getId()
            holdLimitBreaches.get(0).getBalanceReservationId() == addedHoldLimitBreachId2.getBalanceReservationId()
            holdLimitBreaches.get(0).getUpdatedAt().truncatedTo(ChronoUnit.MILLIS) == holdLimitBreaches.get(0).getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            holdLimitBreaches.get(0).getCreatedAt().truncatedTo(ChronoUnit.MILLIS) == addedHoldLimitBreachId2.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            holdLimitBreaches.get(0).getClosedAt() == null
            closedHoldLimitBreach1.closedAt != null
    }

    def "getHoldLimitBreachById works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = 3L
        when:
            def addedHoldLimitBreach = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, new Money(SiteCurrency.MYR, BigDecimal.TEN))
        then:
            var holdLimitBreachTask = holdLimitBreachRecordService.getHoldLimitBreachById(addedHoldLimitBreach.getId())
            holdLimitBreachTask.id == addedHoldLimitBreach.id
            holdLimitBreachTask.profileId == addedHoldLimitBreach.profileId
            holdLimitBreachTask.balanceReservationId == addedHoldLimitBreach.balanceReservationId
            holdLimitBreachTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == addedHoldLimitBreach.createdAt.truncatedTo(ChronoUnit.MILLIS)
    }

    def "getHoldLimitBreachByBalanceReservationId works as expected if HoldLimitBreach exists"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = 3L
        when:
            def addedHoldLimitBreach = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, new Money(SiteCurrency.MYR, BigDecimal.TEN))
        then:
            var holdLimitBreachTask = holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(addedHoldLimitBreach.getBalanceReservationId())
            holdLimitBreachTask.get().id == addedHoldLimitBreach.id
            holdLimitBreachTask.get().profileId == addedHoldLimitBreach.profileId
            holdLimitBreachTask.get().balanceReservationId == addedHoldLimitBreach.balanceReservationId
            holdLimitBreachTask.get().createdAt.truncatedTo(ChronoUnit.MILLIS) == addedHoldLimitBreach.createdAt.truncatedTo(ChronoUnit.MILLIS)
    }

    def "getHoldLimitBreachByBalanceReservationId works as expected if HoldLimitBreach  does not exist"() {
        when:
            var holdLimitBreach = holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(3L)
        then:
            holdLimitBreach.isEmpty()
    }

    def "getHoldLimitBreachByBalanceReservationId returns most recent task when multiple tasks exist with same reservationId"() {
        given:
            Long profileId = 2L
            Long sameBalanceReservationId = 5L

        when:
            def firstHoldLimitBreach = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, sameBalanceReservationId, new Money(SiteCurrency.MYR, BigDecimal.TEN))
            sleep(1)
            def secondHoldLimitBreach = holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, sameBalanceReservationId, new Money(SiteCurrency.MYR, BigDecimal.TEN))

        then:
            var result = holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(sameBalanceReservationId)
            result.isPresent()
            result.get().id == firstHoldLimitBreach.id
            result.get().profileId == firstHoldLimitBreach.profileId
            result.get().balanceReservationId == sameBalanceReservationId
            result.get().createdAt.isBefore(secondHoldLimitBreach.createdAt)
    }
}
