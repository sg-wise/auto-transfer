package com.transferwise.autotransfer.cron

import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.tasks.impl.jobs.interfaces.IJob
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class JpyLimitExceedReminderNotificationCronJobTest extends Specification {
    private final IJob job = new JpyLimitExceedReminderNotificationCronJob(null, null, null, null)

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    @Unroll
    def "test get next run time"(String nowDatetime, String expectedExecutionDatetime) {
        given:
            Instant now = Instant.parse(nowDatetime)
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("UTC")))
        when:
            def executionTime = job.getNextRunTime()
        then:
            executionTime == ZonedDateTime.parse(expectedExecutionDatetime)
        where:
            nowDatetime            | expectedExecutionDatetime
            // 11AM Japan time
            "2025-01-01T02:00:00Z" | "2025-01-01T12:00:00+09:00[Asia/Tokyo]"
            // 12PM Japan time
            "2025-01-01T03:00:00Z" | "2025-01-01T18:00:00+09:00[Asia/Tokyo]"
            // 5PM Japan time
            "2025-01-01T08:00:00Z" | "2025-01-01T18:00:00+09:00[Asia/Tokyo]"
            // 6PM Japan time
            "2025-01-01T09:00:00Z" | "2025-01-02T12:00:00+09:00[Asia/Tokyo]"
    }
}
