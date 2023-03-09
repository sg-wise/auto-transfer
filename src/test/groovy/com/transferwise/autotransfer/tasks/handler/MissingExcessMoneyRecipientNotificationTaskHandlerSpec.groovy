package com.transferwise.autotransfer.tasks.handler

import com.transferwise.autotransfer.tasks.CustomTaskRetryPolicy
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor
import com.transferwise.common.context.TwContextClockHolder
import com.transferwise.tasks.domain.Task
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Ignore
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime;

class MissingExcessMoneyRecipientNotificationTaskHandlerSpec extends Specification {
    @Autowired
    MissingExcessMoneyRecipientNotificationTaskProcessor missingExcessMoneyRecipientNotificationTaskProcessor

    @Ignore
    @Unroll
    def "missing excess money recipient notifs task handler correct retry policy"() {
        given:
            TwContextClockHolder.setClock(Clock.fixed(
                    LocalDateTime.of(LocalDate.of(1996, 1, startDay), LocalTime.of(14, 0)).toInstant(ZoneOffset.UTC)
                    , ZoneOffset.UTC))
            def handler = new MissingExcessMoneyRecipientNotificationTaskHandler(missingExcessMoneyRecipientNotificationTaskProcessor);
            def task = new Task()
            task.processingTriesCount = triesCount

            def retryPolicy = handler.getRetryPolicy(task)
        when:
            def retryTime = retryPolicy.getRetryTime(task, Mock(Throwable))
        then:
            assert retryPolicy instanceof CustomTaskRetryPolicy

            if (expectedNextDay != null) {
                assert retryTime == ZonedDateTime.of(1996, 1, expectedNextDay, 14, 0, 0, 0, ZoneOffset.UTC)
            } else {
                assert retryTime == null
            }
        cleanup:
            TwContextClockHolder.setClock(Clock.systemDefaultZone())
        where:
            triesCount | startDay | expectedNextDay
            1          | 1        | 1 + 3
            2          | 1 + 3    | 4 + 3
            3          | 4 + 3    | 7 + 1
            4          | 7 + 1    | null
    }
}
