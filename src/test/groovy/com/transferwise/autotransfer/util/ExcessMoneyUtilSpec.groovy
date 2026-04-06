package com.transferwise.autotransfer.util

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.common.baseutils.clock.ClockHolder
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ExcessMoneyUtilSpec extends Specification {

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    @Unroll
    def "getExcessMoneyTaskRunTime returns immediate time when refund frequency is IMMEDIATE"() {
        given: "current time is #currentTime"
            def zoneId = ZoneId.of("Asia/Singapore")
            def currentDateTime = ZonedDateTime.of(currentDate.atTime(currentTime), zoneId)
            ClockHolder.setClock(Clock.fixed(currentDateTime.toInstant(), zoneId))
        and: "refund time is configured for immediate refund"
            def refundTime = Mock(ExcessMoneyRefundRule.RefundTime) {
                getRefundFrequency() >> ExcessMoneyRefundRule.RefundTime.RefundFrequency.IMMEDIATE
                getRefundTimeZone() >> zoneId
            }
        when:
            def result = ExcessMoneyUtil.getExcessMoneyTaskRunTime(refundTime)
        then:
            result == currentDateTime
        where:
            currentDate              | currentTime
            LocalDate.of(2025, 3, 9) | LocalTime.of(10, 30)
            LocalDate.of(2025, 3, 9) | LocalTime.of(23, 45)
            LocalDate.of(2025, 3, 9) | LocalTime.of(0, 15)
    }

    @Unroll
    def "getExcessMoneyTaskRunTime returns immediate time when current time is after EOD window start (#currentTime)"() {
        given: "current time is #currentTime which is after 23:15"
            def zoneId = ZoneId.of("Asia/Singapore")
            def currentDate = LocalDate.of(2025, 3, 9)
            def currentDateTime = ZonedDateTime.of(currentDate.atTime(currentTime), zoneId)
            ClockHolder.setClock(Clock.fixed(currentDateTime.toInstant(), zoneId))
        and: "refund time is configured for EOD refund"
            def refundTime = Mock(ExcessMoneyRefundRule.RefundTime) {
                getRefundFrequency() >> ExcessMoneyRefundRule.RefundTime.RefundFrequency.END_OF_DAY
                getRefundTimeZone() >> zoneId
            }
        when:
            def result = ExcessMoneyUtil.getExcessMoneyTaskRunTime(refundTime)
        then:
            result == currentDateTime
        where:
            currentTime << [
                LocalTime.of(23, 15),
                LocalTime.of(23, 30),
                LocalTime.of(23, 45),
                LocalTime.of(23, 59, 59)
            ]
    }

    @Unroll
    def "getExcessMoneyTaskRunTime schedules for EOD window when current time is before 23:15 (#currentTime)"() {
        given: "current time is #currentTime which is before 23:15"
            def zoneId = ZoneId.of("Asia/Kuala_Lumpur")
            def currentDate = LocalDate.of(2025, 3, 9)
            def currentDateTime = ZonedDateTime.of(currentDate.atTime(currentTime), zoneId)
            ClockHolder.setClock(Clock.fixed(currentDateTime.toInstant(), zoneId))
        and: "refund time is configured for EOD refund"
            def refundTime = Mock(ExcessMoneyRefundRule.RefundTime) {
                getRefundFrequency() >> ExcessMoneyRefundRule.RefundTime.RefundFrequency.END_OF_DAY
                getRefundTimeZone() >> zoneId
            }
        and: "expected time is 23:15 on the same day"
            def expectedDateTime = ZonedDateTime.of(currentDate.atTime(LocalTime.of(23, 15, 0, 0)), zoneId)
        when:
            def result = ExcessMoneyUtil.getExcessMoneyTaskRunTime(refundTime)
        then:
            result == expectedDateTime
        where:
            currentTime << [
                LocalTime.of(0, 0),
                LocalTime.of(10, 30),
                LocalTime.of(18, 45),
                LocalTime.of(23, 14, 59)
            ]
    }

    def "getExcessMoneyTaskRunTime respects timezone configuration"() {
        given: "current time in different timezones"
            def malaysiaZone = ZoneId.of("Asia/Kuala_Lumpur")
            def currentDate = LocalDate.of(2025, 3, 9)
            def currentTime = LocalTime.of(10, 30)
            def currentDateTime = ZonedDateTime.of(currentDate.atTime(currentTime), malaysiaZone)
            ClockHolder.setClock(Clock.fixed(currentDateTime.toInstant(), malaysiaZone))
        and: "refund time is configured for Singapore timezone with END_OF_DAY refund"
            def singaporeZone = ZoneId.of("Asia/Singapore")
            def refundTime = Mock(ExcessMoneyRefundRule.RefundTime) {
                getRefundFrequency() >> ExcessMoneyRefundRule.RefundTime.RefundFrequency.END_OF_DAY
                getRefundTimeZone() >> singaporeZone
            }
        when:
            def result = ExcessMoneyUtil.getExcessMoneyTaskRunTime(refundTime)
        then: "result should be in Singapore timezone"
            result.getZone() == singaporeZone
            result.toLocalTime() == LocalTime.of(23, 15, 0, 0)
    }
}
