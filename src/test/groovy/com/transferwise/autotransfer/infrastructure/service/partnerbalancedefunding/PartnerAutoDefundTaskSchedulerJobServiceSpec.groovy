package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding

import com.transferwise.autotransfer.cron.TriggerBalanceAutoDefundFlowCronJob
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig
import com.transferwise.tasks.ITaskDataSerializer
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.domain.BaseTask
import com.transferwise.tasks.impl.jobs.JobsService
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.PartnerFactory.anAutoDefundPartnerConfig
import static com.transferwise.autotransfer.tasks.TaskType.PARTNER_BALANCE_AUTO_DEFUND_CRON_SCHEDULER

class PartnerAutoDefundTaskSchedulerJobServiceSpec extends Specification {

    private PartnersService partnersService = Mock()
    private JobsService jobsService = Mock()
    private ITaskDataSerializer taskDataSerializer = Mock()
    private ITasksService tasksService = Mock()
    private PartnerAutoDefundMetrics metrics = Mock()

    private PartnerAutoDefundTaskSchedulerJobService service

    def setup() {
        service = new PartnerAutoDefundTaskSchedulerJobService(
                taskDataSerializer,
                tasksService,
                partnersService,
                jobsService,
                metrics
        )
    }

    def "ensureAllAutoTransferTaskSchedulersRegistered should register schedulers for all partners and balances"() {
        given:
            def partner1 = AutoDefundPartnerConfig.builder()
                    .partnerId("partner-1")
                    .profileId(101L)
                    .balanceIdToRecipientId([1001L: 2001L, 1002L: 2002L])
                    .balanceIdToDefundThreshold([1001L: new BigDecimal("1000.00"), 1002L: new BigDecimal("2000.00")])
                    .balanceIdToDefundCron([1001L: "0 0 12 * * *", 1002L: "0 0 15 * * *"])
                    .build()

            def partner2 = AutoDefundPartnerConfig.builder()
                    .partnerId("partner-2")
                    .profileId(102L)
                    .balanceIdToRecipientId([1003L: 2003L])
                    .balanceIdToDefundThreshold([1003L: new BigDecimal("3000.00")])
                    .balanceIdToDefundCron([1003L: "0 0 18 * * *"])
                    .build()

            partnersService.getAutoDefundPartners() >> [partner1, partner2]
            jobsService.getJobFor(_) >> null // No jobs exist yet

        when:
            service.ensureAllAutoTransferTaskSchedulersRegistered()

        then:
            // Verify that three schedulers are registered (for the three balances across both partners)
            3 * jobsService.register(_ as TriggerBalanceAutoDefundFlowCronJob)

            // Verify metrics are incremented
            1 * metrics.incrementAutoDefundCronJobCreated("partner-1", 1001L)
            1 * metrics.incrementAutoDefundCronJobCreated("partner-1", 1002L)
            1 * metrics.incrementAutoDefundCronJobCreated("partner-2", 1003L)
            0 * metrics.incrementAutoDefundCronJobFailure(_, _)
    }

    def "ensureAllAutoTransferTaskSchedulersRegistered should not register already registered schedulers"() {
        given:
            def partner = anAutoDefundPartnerConfig("partner-1")
            partnersService.getAutoDefundPartners() >> [partner]

            // Mock that the job already exists
            jobsService.getJobFor(_ as BaseTask) >> new TriggerBalanceAutoDefundFlowCronJob(
                    partnersService, taskDataSerializer, tasksService, "partner-1", 12345L
            )

        when:
            service.ensureAllAutoTransferTaskSchedulersRegistered()

        then:
            // Verify no new jobs are registered
            0 * jobsService.register(_)
            0 * metrics.incrementAutoDefundCronJobCreated(_, _)
    }

    def "ensureAllAutoTransferTaskSchedulersRegistered should handle exceptions during registration"() {
        given:
            def partner = anAutoDefundPartnerConfig("partner-1")
            partnersService.getAutoDefundPartners() >> [partner]

            // Mock that job registration fails
            jobsService.getJobFor(_) >> null
            jobsService.register(_ as TriggerBalanceAutoDefundFlowCronJob) >> { throw new RuntimeException("Test exception") }

        when:
            service.ensureAllAutoTransferTaskSchedulersRegistered()

        then:
            // Verify failure metric is incremented
            1 * metrics.incrementAutoDefundCronJobFailure("partner-1", 12345L)
            0 * metrics.incrementAutoDefundCronJobCreated(_, _)
    }

    def "ensureAllAutoTransferTaskSchedulersRegistered should handle exceptions from partner service"() {
        given:
            partnersService.getAutoDefundPartners() >> { throw new RuntimeException("Test exception") }

        when:
            service.ensureAllAutoTransferTaskSchedulersRegistered()

        then:
            // No metrics should be called since we failed before processing any partners
            0 * metrics._
            // No jobs should be registered
            0 * jobsService.register(_)
            // Method completes without throwing exception
            noExceptionThrown()
    }

    def "createScheduledTask should create task with correct type"() {
        given:
            def partnerId = "partner-123"
            def balanceId = 456L
            def expectedType = PARTNER_BALANCE_AUTO_DEFUND_CRON_SCHEDULER.name() + "|" + partnerId + "_" + balanceId

        when:
            BaseTask task = service.createScheduledTask(partnerId, balanceId)

        then:
            task.type == expectedType
    }

    def "isRegistered should return true when job exists"() {
        given:
            def partnerId = "partner-123"
            def balanceId = 456L
            jobsService.getJobFor(_ as BaseTask) >> new TriggerBalanceAutoDefundFlowCronJob(
                    partnersService, taskDataSerializer, tasksService, partnerId, balanceId
            )

        when:
            boolean registered = service.isRegistered(partnerId, balanceId)

        then:
            registered
    }

    def "isRegistered should return false when job does not exist"() {
        given:
            def partnerId = "partner-123"
            def balanceId = 456L
            jobsService.getJobFor(_ as BaseTask) >> null

        when:
            boolean registered = service.isRegistered(partnerId, balanceId)

        then:
            !registered
    }

    def "extractPartnerId and extractBalanceId should parse task data correctly"() {
        given:
            def partnerId = "partner-123"
            def balanceId = 456L
            def taskData = partnerId + "_" + balanceId

        when:
            def extractedPartnerId = service.extractPartnerId(taskData)
            def extractedBalanceId = service.extractBalanceId(taskData)

        then:
            extractedPartnerId == partnerId
            extractedBalanceId == balanceId
    }
}
