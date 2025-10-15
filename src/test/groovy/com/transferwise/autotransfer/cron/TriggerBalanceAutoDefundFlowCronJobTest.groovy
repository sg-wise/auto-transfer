package com.transferwise.autotransfer.cron

import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnersService
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.tasks.ITaskDataSerializer
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.domain.ITask
import com.transferwise.tasks.impl.jobs.interfaces.IJob
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

import static com.transferwise.autotransfer.factory.PartnerFactory.anAutoDefundPartnerConfig

class TriggerBalanceAutoDefundFlowCronJobTest extends Specification {

    private PartnersService partnersService = Mock()
    private ITask task = Mock()
    private ITaskDataSerializer taskDataSerializer = Mock()
    private ITasksService tasksService = Mock()

    private final String partnerId = "partner-123"
    private final Long balanceId = 12345L
    private final Long profileId = 456L

    private TriggerBalanceAutoDefundFlowCronJob job

    def setup() {
        job = new TriggerBalanceAutoDefundFlowCronJob(partnersService, taskDataSerializer, tasksService, partnerId, balanceId)
    }

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    @Unroll
    def "getNextRunTime should return correct next execution time based on cron expression"() {
        given:
            def partnerConfig = anAutoDefundPartnerConfig(partnerId)

            // Update the cron expression in the test config
            def balanceToDefundCron = [(balanceId): cronExpression]
            def updatedConfig = AutoDefundPartnerConfig.builder()
                .profileId(profileId)
                .partnerId(partnerId)
                .balanceIdToRecipientId(partnerConfig.balanceIdToRecipientId())
                .balanceIdToDefundThreshold(partnerConfig.balanceIdToDefundThreshold())
                .balanceIdToDefundCron(balanceToDefundCron)
                .build()

            Instant now = Instant.parse(nowDatetime)
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("UTC")))

            partnersService.getAutoDefundPartners() >> [updatedConfig]

        when:
            def nextRunTime = job.getNextRunTime()

        then:
            nextRunTime.toInstant() == Instant.parse(expectedDatetime)

        where:
            nowDatetime            | cronExpression       | expectedDatetime
            "2024-06-01T10:00:00Z" | "0 0 12 * * *"      | "2024-06-01T12:00:00Z" // Same day, later hour
            "2024-06-01T13:00:00Z" | "0 0 12 * * *"      | "2024-06-02T12:00:00Z" // Next day
            "2024-06-01T00:00:00Z" | "0 0 0 * * MON"     | "2024-06-03T00:00:00Z" // Next Monday
            "2024-06-15T00:00:00Z" | "0 0 15 1 * ?"      | "2024-07-01T15:00:00Z" // First day of next month
    }

    def "getNextRunTime should handle missing partner config by returning next day"() {
        given:
            Instant now = Instant.parse("2024-06-01T10:00:00Z")
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("UTC")))
            partnersService.getAutoDefundPartners() >> []

        when:
            def nextRunTime = job.getNextRunTime()

        then:
            nextRunTime == ZonedDateTime.ofInstant(
                now.plus(1, ChronoUnit.DAYS),
                ZoneOffset.UTC
            )
    }

    def "getNextRunTime should handle missing cron config by returning next day"() {
        given:
            def partnerConfig = anAutoDefundPartnerConfig(partnerId)

            // Remove cron for our balanceId
            def balanceToDefundCron = [(9999L): "0 0 12 * * *"] // Different balanceId
            def updatedConfig = AutoDefundPartnerConfig.builder()
                .profileId(profileId)
                .partnerId(partnerId)
                .balanceIdToRecipientId(partnerConfig.balanceIdToRecipientId())
                .balanceIdToDefundThreshold(partnerConfig.balanceIdToDefundThreshold())
                .balanceIdToDefundCron(balanceToDefundCron)
                .build()

            Instant now = Instant.parse("2024-06-01T10:00:00Z")
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("UTC")))

            partnersService.getAutoDefundPartners() >> [updatedConfig]

        when:
            def nextRunTime = job.getNextRunTime()

        then:
            nextRunTime == ZonedDateTime.ofInstant(
                now.plus(1, ChronoUnit.DAYS),
                ZoneOffset.UTC
            )
    }

    def "process should complete successfully when partner config exists"() {
        given:
            def partnerConfig = anAutoDefundPartnerConfig(partnerId)
            partnersService.getAutoDefundPartners() >> [partnerConfig]

        when:
            def result = job.process(task)

        then:
            result.resultCode == IJob.ProcessResult.ResultCode.SUCCESS
    }

    def "process should handle exceptions gracefully"() {
        given:
            partnersService.getAutoDefundPartners() >> { throw new RuntimeException("Test exception") }

        when:
            def result = job.process(task)

        then:
            result.resultCode == IJob.ProcessResult.ResultCode.SUCCESS
    }

    def "getUniqueName should include partnerId and the balanceId"() {
        expect:
            job.getUniqueName() == "TriggerBalanceAutoDefundFlowCronJob" + "#" + partnerId + "_" + balanceId
    }
}
