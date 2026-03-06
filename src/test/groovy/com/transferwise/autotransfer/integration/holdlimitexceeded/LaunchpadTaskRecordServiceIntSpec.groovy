package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskRecordService
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason
import com.transferwise.fx.payment.SiteCurrency
import com.wise.service.task.interfaces.Money

import java.time.temporal.ChronoUnit
import spock.lang.Unroll

class LaunchpadTaskRecordServiceIntSpec extends BaseIntegrationSpec {

    private LaunchpadTaskRecordService launchpadTaskRecordService

    def setup() {
        launchpadTaskRecordService = new LaunchpadTaskRecordService(launchpadTaskRepository)
    }

    @Unroll
    def "createLaunchpadTaskEntry works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = reservationId
        when:
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId, null)
        then:
            var launchpadTask = launchpadTaskRepository.findLaunchpadTaskById(addedLaunchpadTask.getId())
            launchpadTask.id == addedLaunchpadTask.getId()
            launchpadTask.profileId == addedLaunchpadTask.getProfileId()
            launchpadTask.balanceReservationId == addedLaunchpadTask.getBalanceReservationId()
            launchpadTask.createdAt == launchpadTask.updatedAt
            launchpadTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == addedLaunchpadTask.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            launchpadTask.closedAt == null
            launchpadTask.currency == null
            launchpadTask.amount == null
        where:
            reservationId << [3L, null]
    }

    @Unroll
    def "markLaunchpadTaskEntryAsClosed works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = reservationId
        when:
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId, null)
            def closedLaunchpadTask = launchpadTaskRecordService.markLaunchpadTaskEntryAsClosed(addedLaunchpadTask.getId(), closingReason)
        then:
            var launchpadTask = launchpadTaskRepository.findLaunchpadTaskById(addedLaunchpadTask.getId())
            launchpadTask.id == addedLaunchpadTask.getId()
            launchpadTask.id == closedLaunchpadTask.getId()
            launchpadTask.profileId == addedLaunchpadTask.getProfileId()
            launchpadTask.profileId == closedLaunchpadTask.getProfileId()
            launchpadTask.balanceReservationId == addedLaunchpadTask.getBalanceReservationId()
            launchpadTask.balanceReservationId == closedLaunchpadTask.getBalanceReservationId()
            launchpadTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == addedLaunchpadTask.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            launchpadTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == closedLaunchpadTask.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            launchpadTask.updatedAt.truncatedTo(ChronoUnit.MILLIS) != addedLaunchpadTask.getUpdatedAt().truncatedTo(ChronoUnit.MILLIS)
            launchpadTask.updatedAt.truncatedTo(ChronoUnit.MILLIS) == closedLaunchpadTask.getUpdatedAt().truncatedTo(ChronoUnit.MILLIS)
            addedLaunchpadTask.closedAt == null
            closedLaunchpadTask.closingReason == closingReason
            launchpadTask.closedAt.truncatedTo(ChronoUnit.MILLIS) == closedLaunchpadTask.getClosedAt().truncatedTo(ChronoUnit.MILLIS)
        where:
            reservationId | closingReason
            3L            | null
            null          | LaunchpadTaskClosingReason.REFUND_TO_SENDER
            3L            | LaunchpadTaskClosingReason.REFUND_TO_SENDER
            null          | null
    }

    def "getAllOpenLaunchpadTaskForProfileId works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId1 = 3L
            Long balanceReservationId2 = 6L
        when:
            def addedLaunchpadTaskId1 = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId1, null)
            def addedLaunchpadTaskId2 = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId2, null)
            def closedLaunchpadTaskId1 = launchpadTaskRecordService.markLaunchpadTaskEntryAsClosed(addedLaunchpadTaskId1.getId(), null)
        then:
            var launchpadTasks = launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId)
            launchpadTasks.size() == 1
            launchpadTasks.get(0).getId() == addedLaunchpadTaskId2.getId()
            launchpadTasks.get(0).getBalanceReservationId() == addedLaunchpadTaskId2.getBalanceReservationId()
            launchpadTasks.get(0).getUpdatedAt().truncatedTo(ChronoUnit.MILLIS) == launchpadTasks.get(0).getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            launchpadTasks.get(0).getCreatedAt().truncatedTo(ChronoUnit.MILLIS) == addedLaunchpadTaskId2.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            launchpadTasks.get(0).getClosedAt() == null
            closedLaunchpadTaskId1.closedAt != null
    }

    def "getLaunchpadTaskById works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = 3L
        when:
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId, null)
        then:
            var launchpadTask = launchpadTaskRecordService.getLaunchpadTaskById(addedLaunchpadTask.getId())
            launchpadTask.id == addedLaunchpadTask.id
            launchpadTask.profileId == addedLaunchpadTask.profileId
            launchpadTask.balanceReservationId == addedLaunchpadTask.balanceReservationId
            launchpadTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == addedLaunchpadTask.createdAt.truncatedTo(ChronoUnit.MILLIS)
    }

    def "getLaunchpadTaskByBalanceReservationId works as expected if launchpadTask exists"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = 3L
        when:
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId, null)
        then:
            var launchpadTask = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(addedLaunchpadTask.getBalanceReservationId())
            launchpadTask.get().id == addedLaunchpadTask.id
            launchpadTask.get().profileId == addedLaunchpadTask.profileId
            launchpadTask.get().balanceReservationId == addedLaunchpadTask.balanceReservationId
            launchpadTask.get().createdAt.truncatedTo(ChronoUnit.MILLIS) == addedLaunchpadTask.createdAt.truncatedTo(ChronoUnit.MILLIS)
    }

    def "getLaunchpadTaskByBalanceReservationId works as expected if launchpadTask  does not exist"() {
        when:
            var launchpadTask = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(3L)
        then:
            launchpadTask.isEmpty()
    }

    def "getLaunchpadTaskByBalanceReservationId returns most recent task when multiple tasks exist with same reservationId"() {
        given:
            Long profileId = 2L
            Long sameBalanceReservationId = 5L

        when:
            def firstLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, sameBalanceReservationId, null)
            sleep(1)
            def secondLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, sameBalanceReservationId, null)

        then:
            var result = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(sameBalanceReservationId)
            result.isPresent()
            result.get().id == firstLaunchpadTask.id
            result.get().profileId == firstLaunchpadTask.profileId
            result.get().balanceReservationId == sameBalanceReservationId
            result.get().createdAt.isBefore(secondLaunchpadTask.createdAt)
    }

    def "createLaunchpadTaskEntry persists currency and amount when Money is provided"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = 3L
            Money money = new Money(SiteCurrency.MYR, BigDecimal.valueOf(100.50))
        when:
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId, money)
        then:
            var launchpadTask = launchpadTaskRepository.findLaunchpadTaskById(addedLaunchpadTask.getId())
            launchpadTask.currency == "MYR"
            launchpadTask.amount == BigDecimal.valueOf(100.50)
            launchpadTask.profileId == profileId
            launchpadTask.balanceReservationId == balanceReservationId
    }

    @Unroll
    def "createLaunchpadTaskEntry handles different currencies and amounts"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = 3L
            Money money = new Money(currency, amount)
        when:
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId, money)
        then:
            var launchpadTask = launchpadTaskRepository.findLaunchpadTaskById(addedLaunchpadTask.getId())
            launchpadTask.currency == expectedCurrency
            launchpadTask.amount == amount
        where:
            currency            | amount                        | expectedCurrency
            SiteCurrency.MYR    | BigDecimal.valueOf(100.50)    | "MYR"
            SiteCurrency.GBP    | BigDecimal.valueOf(250.75)    | "GBP"
            SiteCurrency.USD    | BigDecimal.valueOf(1000.00)   | "USD"
            SiteCurrency.SGD    | BigDecimal.valueOf(50.25)     | "SGD"
    }
}
