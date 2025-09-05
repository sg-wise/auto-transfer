package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskRecordService
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason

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
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId)
        then:
            var launchpadTask = launchpadTaskRepository.findLaunchpadTaskById(addedLaunchpadTask.getId())
            launchpadTask.id == addedLaunchpadTask.getId()
            launchpadTask.profileId == addedLaunchpadTask.getProfileId()
            launchpadTask.balanceReservationId == addedLaunchpadTask.getBalanceReservationId()
            launchpadTask.createdAt == launchpadTask.updatedAt
            launchpadTask.createdAt.truncatedTo(ChronoUnit.MILLIS) == addedLaunchpadTask.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            launchpadTask.closedAt == null
        where:
            reservationId << [3L, null]
    }

    @Unroll
    def "markLaunchpadTaskEntryAsClosed works as expected"() {
        given:
            Long profileId = 2L
            Long balanceReservationId = reservationId
        when:
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId)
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
            def addedLaunchpadTaskId1 = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId1)
            def addedLaunchpadTaskId2 = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId2)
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
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId)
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
            def addedLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId)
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
            def firstLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, sameBalanceReservationId)
            sleep(1)
            def secondLaunchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, sameBalanceReservationId)

        then:
            var result = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(sameBalanceReservationId)
            result.isPresent()
            result.get().id == firstLaunchpadTask.id
            result.get().profileId == firstLaunchpadTask.profileId
            result.get().balanceReservationId == sameBalanceReservationId
            result.get().createdAt.isBefore(secondLaunchpadTask.createdAt)
    }
}
