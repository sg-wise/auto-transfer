package com.transferwise.autotransfer.cron

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking
import com.transferwise.autotransfer.persistence.repository.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRepository
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.tasks.impl.jobs.interfaces.IJob
import org.awaitility.core.ConditionTimeoutException
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

import static com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState.*
import static org.mockito.Mockito.doReturn

class JpyLadUnusedFundsReminderCronJobIntTest extends BaseIntegrationSpec {

    @Autowired
    JpyLadUnusedFundsReminderCronJob cronJob

    @Autowired
    JpyLadUnusedFundsTrackingRepository repository

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    @Unroll
    def "should enqueue reminder task for tracking in #state state for #daysOld+ days"() {
        given: "a tracking record created in the past"
            def tracking = repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(state)
                .build())

        and: "move clock forward by daysOld days"
            def futureTime = Instant.now().plus(daysOld, ChronoUnit.DAYS)
            ClockHolder.setClock(Clock.fixed(futureTime, ZoneId.systemDefault()))

        when: "cron job processes"
            def result = cronJob.process(null)

        then: "task is created successfully"
            result.resultCode == IJob.ProcessResult.ResultCode.SUCCESS

        and: "reminder task is enqueued"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name(), null, 1)
            tasks.size() == 1

        where:
            state                | daysOld | profileId
            TRACKING_STARTED     | 31      | 123L
            FIRST_REMINDER_SENT  | 61      | 456L
            SECOND_REMINDER_SENT | 91      | 789L
    }

    @Unroll
    def "should not enqueue task for #scenario"() {
        given: "a tracking record created now"
            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(state)
                .closedAt(closedAt)
                .build())

        and: "move clock forward but not enough days"
            def futureTime = Instant.now().plus(daysOld, ChronoUnit.DAYS)
            ClockHolder.setClock(Clock.fixed(futureTime, ZoneId.systemDefault()))

        and: "cron job processes"
            cronJob.process(null)

        when: "waiting for task to be enqueued"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name(), null, 1)

        then: "no task is created"
            thrown(ConditionTimeoutException)

        where:
            scenario                                 | state                          | daysOld | closedAt                     | profileId
            "tracking less than 30 days old"         | TRACKING_STARTED               | 29      | null                         | 111L
            "first reminder sent less than 60 days"  | FIRST_REMINDER_SENT            | 59      | null                         | 222L
            "second reminder sent less than 90 days" | SECOND_REMINDER_SENT           | 89      | null                         | 333L
            "closed tracking - FUNDS_USED"           | TRACKING_STOPPED_FUNDS_USED    | 31      | Instant.now()                | 444L
            "closed tracking - NEW_RECEIVE"          | TRACKING_STOPPED_NEW_RECEIVE   | 31      | Instant.now()                | 555L
            "closed tracking - MAX_REMINDERS"        | TRACKING_STOPPED_MAX_REMINDERS | 91      | Instant.now()                | 666L
    }

    def "should not create duplicate task when cron runs multiple times"() {
        given: "a tracking record created now"
            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(555L)
                .state(TRACKING_STARTED)
                .build())

        and: "move clock forward 31 days"
            ClockHolder.setClock(Clock.fixed(Instant.now().plus(31, ChronoUnit.DAYS), ZoneId.systemDefault()))

        when: "cron job runs first time"
            cronJob.process(null)

        and: "cron job runs again (retry scenario)"
            cronJob.process(null)

        then: "only one task exists"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name(), null, 1)
            tasks.size() == 1
    }

    def "should enqueue tasks for multiple profiles"() {
        given: "three tracking records created now"
            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(666L)
                .state(TRACKING_STARTED)
                .build())

            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(777L)
                .state(FIRST_REMINDER_SENT)
                .build())

            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(888L)
                .state(SECOND_REMINDER_SENT)
                .build())

        and: "move clock forward 91 days (covers all thresholds)"
            ClockHolder.setClock(Clock.fixed(Instant.now().plus(91, ChronoUnit.DAYS), ZoneId.systemDefault()))

        when: "cron job processes"
            def result = cronJob.process(null)

        then: "all three tasks are created"
            result.resultCode == IJob.ProcessResult.ResultCode.SUCCESS
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name(), null, 3)
            tasks.size() == 3
    }

    @Unroll
    def "should enqueue reminder task for test profile with test intervals enabled after #minutesOld minutes"() {
        given: "test profile has test intervals feature flag enabled"
            def testProfileId = 999L
            doReturn(true).when(features).isEnabledForProfile("jpy-lad-test-intervals-enabled", testProfileId)

        and: "a tracking record for test profile"
            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(testProfileId)
                .state(state)
                .build())

        and: "move clock forward by minutesOld minutes"
            def futureTime = Instant.now().plus(minutesOld, ChronoUnit.MINUTES)
            ClockHolder.setClock(Clock.fixed(futureTime, ZoneId.systemDefault()))

        when: "cron job processes"
            def result = cronJob.process(null)

        then: "task is created successfully"
            result.resultCode == IJob.ProcessResult.ResultCode.SUCCESS

        and: "reminder task is enqueued"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name(), null, 1)
            tasks.size() == 1

        where:
            state                | minutesOld
            TRACKING_STARTED     | 11
            FIRST_REMINDER_SENT  | 21
            SECOND_REMINDER_SENT | 31
    }

    @Unroll
    def "should not enqueue reminder for test profile before test interval threshold of #minutesOld minutes"() {
        given: "test profile has test intervals feature flag enabled"
            def testProfileId = 998L
            doReturn(true).when(features).isEnabledForProfile("jpy-lad-test-intervals-enabled", testProfileId)

        and: "a tracking record for test profile"
            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(testProfileId)
                .state(state)
                .build())

        and: "move clock forward but not enough"
            def futureTime = Instant.now().plus(minutesOld, ChronoUnit.MINUTES)
            ClockHolder.setClock(Clock.fixed(futureTime, ZoneId.systemDefault()))

        and: "cron job processes"
            cronJob.process(null)

        when: "waiting for task to be enqueued"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name(), null, 1)

        then: "no task is created"
            thrown(ConditionTimeoutException)

        where:
            state                | minutesOld
            TRACKING_STARTED     | 9
            FIRST_REMINDER_SENT  | 19
            SECOND_REMINDER_SENT | 29
    }

    def "should handle mixed profiles with test and production intervals"() {
        given: "test profile has feature flag enabled"
            def testProfileId = 1000L
            doReturn(true).when(features).isEnabledForProfile("jpy-lad-test-intervals-enabled", testProfileId)

        and: "production profile does not have feature flag"
            def prodProfileId = 1001L
            doReturn(false).when(features).isEnabledForProfile("jpy-lad-test-intervals-enabled", prodProfileId)

        and: "tracking records for both profiles"
            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(testProfileId)
                .state(TRACKING_STARTED)
                .build())

            repository.save(JpyLadUnusedFundsTracking.builder()
                .profileId(prodProfileId)
                .state(TRACKING_STARTED)
                .build())

        and: "move clock forward 15 minutes (test: yes, prod: no)"
            ClockHolder.setClock(Clock.fixed(Instant.now().plus(15, ChronoUnit.MINUTES), ZoneId.systemDefault()))

        when: "cron job processes"
            def result = cronJob.process(null)

        then: "only test profile gets reminder (prod needs 30 days)"
            result.resultCode == IJob.ProcessResult.ResultCode.SUCCESS
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.JPY_LAD_UNUSED_FUNDS_REMINDER.name(), null, 1)
            tasks.size() == 1
            // The task should be for the test profile
    }
}
