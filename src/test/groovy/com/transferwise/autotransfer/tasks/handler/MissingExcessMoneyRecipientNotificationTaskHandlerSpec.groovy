package com.transferwise.autotransfer.tasks.handler

import com.transferwise.autotransfer.tasks.CustomTaskRetryPolicy
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor
import com.transferwise.common.context.TwContextClockHolder
import com.transferwise.tasks.domain.Task
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime;

class MissingExcessMoneyRecipientNotificationTaskHandlerSpec extends Specification {
    @Autowired
    MissingExcessMoneyRecipientNotificationTaskProcessor missingExcessMoneyRecipientNotificationTaskProcessor

    @Unroll
    def "missing excess money recipient notifs task handler correct retry policy"() {
        given:
            def intendedStartInstant = Instant.now()
                    .atZone(ZoneOffset.UTC)
                    .withDayOfMonth(startDay)
                    .withMonth(3)
                    .withYear(2023)
                    .withHour(6)
                    .withMinute(0)
                    .withSecond(0)
                    .withNano(0)
                    .toInstant()
            TwContextClockHolder.setClock(Clock.fixed(intendedStartInstant, ZoneOffset.UTC))

            def handler = new MissingExcessMoneyRecipientNotificationTaskHandler(missingExcessMoneyRecipientNotificationTaskProcessor);
            def task = new Task()
            task.processingTriesCount = triesCount

            def retryPolicy = handler.getRetryPolicy(task)
        when:
            def retryTime = retryPolicy.getRetryTime(task, Mock(Throwable))
        then:
            assert retryPolicy instanceof CustomTaskRetryPolicy

            if (expectedNextDay != null) {
                assert retryTime == ZonedDateTime.of(2023, 3, expectedNextDay, 06, 0, 0, 0, ZoneOffset.UTC)
            } else {
                assert retryTime == null
            }
        cleanup:
            TwContextClockHolder.setClock(Clock.systemDefaultZone())
        where:
            triesCount | startDay | expectedNextDay
            1          | 10       | 10 + 3
            2          | 13       | 13 + 3
            3          | 16       | 16 + 1
            4          | 17       | null
            2          | 9        | 9 + 5
    }
}
