package com.transferwise.autotransfer.integration.jpyladunusedfundstracking

import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState
import com.transferwise.autotransfer.persistence.repository.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRepository
import org.springframework.beans.factory.annotation.Autowired

import java.time.temporal.ChronoUnit

class JpyLadUnusedFundsTrackingRecordServiceIntSpec extends BaseIntegrationSpec {

    private JpyLadUnusedFundsTrackingRecordService recordService

    def setup() {
        recordService = new JpyLadUnusedFundsTrackingRecordService(jpyLadUnusedFundsTrackingRepository)
    }

    def "startTracking creates a new tracking record with TRACKING_STARTED state"() {
        given:
            Long profileId = 123L
        when:
            def tracking = recordService.startTracking(profileId)
        then:
            tracking.id != null
            tracking.profileId == profileId
            tracking.state == JpyLadUnusedFundsTrackingState.TRACKING_STARTED
            tracking.startedAt != null
            tracking.updatedAt != null
            tracking.closedAt == null
            tracking.startedAt.truncatedTo(ChronoUnit.MILLIS) == tracking.updatedAt.truncatedTo(ChronoUnit.MILLIS)
    }

    def "markFirstReminderSent transitions state to FIRST_REMINDER_SENT"() {
        given:
            Long profileId = 123L
            def tracking = recordService.startTracking(profileId)
        when:
            recordService.markFirstReminderSent(profileId)
        then:
            def updated = recordService.getOpenTrackingForProfileId(profileId).get()
            updated.id == tracking.id
            updated.state == JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT
            updated.closedAt == null
    }

    def "markSecondReminderSent transitions state to SECOND_REMINDER_SENT"() {
        given:
            Long profileId = 123L
            recordService.startTracking(profileId)
            recordService.markFirstReminderSent(profileId)
        when:
            recordService.markSecondReminderSent(profileId)
        then:
            def updated = recordService.getOpenTrackingForProfileId(profileId).get()
            updated.state == JpyLadUnusedFundsTrackingState.SECOND_REMINDER_SENT
            updated.closedAt == null
    }

    def "closeTrackingMaxRemindersReached closes tracking with correct state"() {
        given:
            Long profileId = 123L
            def tracking = recordService.startTracking(profileId)
        when:
            recordService.closeTrackingMaxRemindersReached(profileId)
        then:
            def closed = jpyLadUnusedFundsTrackingRepository.findById(tracking.id).get()
            closed.state == JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_MAX_REMINDERS
            closed.closedAt != null
    }

    def "closeTrackingFundsUsed closes tracking with correct state"() {
        given:
            Long profileId = 123L
            recordService.startTracking(profileId)
        when:
            recordService.closeTrackingFundsUsed(profileId)
        then:
            def allTrackings = jpyLadUnusedFundsTrackingRepository.findAll().toList()
            allTrackings.size() == 1
            allTrackings[0].state == JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_FUNDS_USED
            allTrackings[0].closedAt != null
    }

    def "closeTrackingNewReceive closes tracking with correct state"() {
        given:
            Long profileId = 123L
            recordService.startTracking(profileId)
        when:
            recordService.closeTrackingNewReceive(profileId)
        then:
            def allTrackings = jpyLadUnusedFundsTrackingRepository.findAll().toList()
            allTrackings.size() == 1
            allTrackings[0].state == JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_NEW_RECEIVE
            allTrackings[0].closedAt != null
    }

    def "getOpenTrackingForProfileId returns empty when no tracking exists"() {
        when:
            def result = recordService.getOpenTrackingForProfileId(999L)
        then:
            result.isEmpty()
    }

    def "getOpenTrackingForProfileId returns open tracking when it exists"() {
        given:
            Long profileId = 123L
            def tracking = recordService.startTracking(profileId)
        when:
            def result = recordService.getOpenTrackingForProfileId(profileId)
        then:
            result.isPresent()
            result.get().id == tracking.id
            result.get().profileId == profileId
    }

    def "getOpenTrackingForProfileId returns empty after tracking is closed"() {
        given:
            Long profileId = 123L
            recordService.startTracking(profileId)
            recordService.closeTrackingFundsUsed(profileId)
        when:
            def result = recordService.getOpenTrackingForProfileId(profileId)
        then:
            result.isEmpty()
    }

    def "hasOpenTracking returns true when open tracking exists"() {
        given:
            Long profileId = 123L
            recordService.startTracking(profileId)
        when:
            def result = recordService.hasOpenTracking(profileId)
        then:
            result == true
    }

    def "hasOpenTracking returns false when no open tracking exists"() {
        when:
            def result = recordService.hasOpenTracking(999L)
        then:
            result == false
    }

    def "hasOpenTracking returns false after tracking is closed"() {
        given:
            Long profileId = 123L
            recordService.startTracking(profileId)
            recordService.closeTrackingMaxRemindersReached(profileId)
        when:
            def result = recordService.hasOpenTracking(profileId)
        then:
            result == false
    }

    def "startTracking closes existing open tracking before creating new one"() {
        given:
            Long profileId = 123L
            def firstTracking = recordService.startTracking(profileId)
            recordService.markFirstReminderSent(profileId)
        when:
            def secondTracking = recordService.startTracking(profileId)
        then:
            // First tracking should be closed
            def closedTracking = jpyLadUnusedFundsTrackingRepository.findById(firstTracking.id).get()
            closedTracking.state == JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_NEW_RECEIVE
            closedTracking.closedAt != null

            // Second tracking should be open
            secondTracking.id != firstTracking.id
            secondTracking.state == JpyLadUnusedFundsTrackingState.TRACKING_STARTED
            secondTracking.closedAt == null

            // Only one open tracking exists
            def openTracking = recordService.getOpenTrackingForProfileId(profileId)
            openTracking.isPresent()
            openTracking.get().id == secondTracking.id
    }

    def "getOpenTrackingForProfileId returns most recent when multiple open exist (data corruption scenario)"() {
        given:
            Long profileId = 123L
            def first = JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(JpyLadUnusedFundsTrackingState.TRACKING_STARTED)
                .build()
            jpyLadUnusedFundsTrackingRepository.save(first)
            sleep(10)
            def second = JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT)
                .build()
            jpyLadUnusedFundsTrackingRepository.save(second)
        when:
            def result = recordService.getOpenTrackingForProfileId(profileId)
        then:
            result.isPresent()
            result.get().id == second.id
            result.get().startedAt.isAfter(first.startedAt)
    }
}
