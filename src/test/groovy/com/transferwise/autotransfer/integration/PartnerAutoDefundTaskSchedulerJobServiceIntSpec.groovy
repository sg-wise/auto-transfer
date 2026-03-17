package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.cron.TriggerBalanceAutoDefundFlowCronJob
import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerAutoDefundMetrics
import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerAutoDefundTaskSchedulerJobService
import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnersService
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig
import com.transferwise.tasks.ITaskDataSerializer
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.domain.BaseTask
import com.transferwise.tasks.domain.IBaseTask
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

@TestPropertySource(properties = ["wiremock.server.port=0"])
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PartnerAutoDefundTaskSchedulerJobServiceIntSpec extends BaseIntegrationSpec {

    @Autowired
    ITaskDataSerializer taskDataSerializer

    @Autowired
    ITasksService tasksService

    @Autowired
    PartnerAutoDefundTaskSchedulerJobService service

    @MockitoBean
    PartnersService partnersService

    @MockitoBean
    PartnerAutoDefundMetrics partnerAutoDefundMetrics

    def "should register auto-defund task scheduler for a partner"() {
        given:
        String partnerId = "test-partner-123"
        Long balanceId = 456L
        Map<Long, String> balanceIdToDefundCron = [(balanceId): "0 0 * * * ?"]  // Run at midnight daily
        Map<Long, Long> balanceIdToRecipientId = [(balanceId): 789L]
        Map<Long, BigDecimal> balanceIdToDefundThreshold = [(balanceId): BigDecimal.valueOf(1000)]

        AutoDefundPartnerConfig partnerConfig = AutoDefundPartnerConfig.builder()
            .partnerId(partnerId)
            .profileId(123L)
            .balanceIdToDefundCron(balanceIdToDefundCron)
            .balanceIdToRecipientId(balanceIdToRecipientId)
            .balanceIdToDefundThreshold(balanceIdToDefundThreshold)
            .build()

        doReturn(Collections.singletonList(partnerConfig)).when(partnersService).getAutoDefundPartners()

        when:
        service.ensureAllAutoTransferTaskSchedulersRegistered()

        then:
        jobIsCreatedAndInitialized(partnerId, balanceId)
    }

    def "should create a job for each balance registered to a single partner"() {
        given:
        String partnerId = "multi-balance-partner"
        Long balanceId1 = 123L
        Long balanceId2 = 456L
        Map<Long, String> balanceIdToDefundCron = [
            (balanceId1): "0 0 * * * ?",
            (balanceId2): "0 12 * * * ?"
        ]
        Map<Long, Long> balanceIdToRecipientId = [
            (balanceId1): 789L,
            (balanceId2): 987L
        ]
        Map<Long, BigDecimal> balanceIdToDefundThreshold = [
            (balanceId1): BigDecimal.valueOf(1000),
            (balanceId2): BigDecimal.valueOf(2000)
        ]

        AutoDefundPartnerConfig partnerConfig = AutoDefundPartnerConfig.builder()
            .partnerId(partnerId)
            .profileId(123L)
            .balanceIdToDefundCron(balanceIdToDefundCron)
            .balanceIdToRecipientId(balanceIdToRecipientId)
            .balanceIdToDefundThreshold(balanceIdToDefundThreshold)
            .build()

        doReturn(Collections.singletonList(partnerConfig)).when(partnersService).getAutoDefundPartners()

        when:
        service.ensureAllAutoTransferTaskSchedulersRegistered()

        then:
        jobIsCreatedAndInitialized(partnerId, balanceId1)

        and:
        jobIsCreatedAndInitialized(partnerId, balanceId2)
    }

    def "should handle multiple partners"() {
        given:
        String partnerId1 = "partner-1"
        String partnerId2 = "partner-2"
        Long balanceId1 = 111L
        Long balanceId2 = 222L

        Map<Long, String> balanceIdToDefundCron1 = [(balanceId1): "0 0 * * * ?"]
        Map<Long, Long> balanceIdToRecipientId1 = [(balanceId1): 333L]
        Map<Long, BigDecimal> balanceIdToDefundThreshold1 = [(balanceId1): BigDecimal.valueOf(1000)]

        Map<Long, String> balanceIdToDefundCron2 = [(balanceId2): "0 12 * * * ?"]
        Map<Long, Long> balanceIdToRecipientId2 = [(balanceId2): 444L]
        Map<Long, BigDecimal> balanceIdToDefundThreshold2 = [(balanceId2): BigDecimal.valueOf(2000)]

        AutoDefundPartnerConfig partnerConfig1 = AutoDefundPartnerConfig.builder()
            .partnerId(partnerId1)
            .profileId(123L)
            .balanceIdToDefundCron(balanceIdToDefundCron1)
            .balanceIdToRecipientId(balanceIdToRecipientId1)
            .balanceIdToDefundThreshold(balanceIdToDefundThreshold1)
            .build()

        AutoDefundPartnerConfig partnerConfig2 = AutoDefundPartnerConfig.builder()
            .partnerId(partnerId2)
            .profileId(456L)
            .balanceIdToDefundCron(balanceIdToDefundCron2)
            .balanceIdToRecipientId(balanceIdToRecipientId2)
            .balanceIdToDefundThreshold(balanceIdToDefundThreshold2)
            .build()

        doReturn(Arrays.asList(partnerConfig1, partnerConfig2)).when(partnersService).getAutoDefundPartners()

        when:
        service.ensureAllAutoTransferTaskSchedulersRegistered()

        then:
        jobIsCreatedAndInitialized(partnerId1, balanceId1)

        and:
        jobIsCreatedAndInitialized(partnerId2, balanceId2)
    }

    def "should not re-register an already registered job"() {
        given:
        String partnerId = "dedup-partner"
        Long balanceId = 789L
        BaseTask task = new BaseTask().setType("TaskJob|" + TriggerBalanceAutoDefundFlowCronJob.getUniqueNameFor(partnerId, balanceId))

        // to verify directly register method isn't called
        def serviceSpy = Mockito.spy(service)

        Map<Long, String> balanceIdToDefundCron = [(balanceId): "0 0 * * * ?"]
        Map<Long, Long> balanceIdToRecipientId = [(balanceId): 456L]
        Map<Long, BigDecimal> balanceIdToDefundThreshold = [(balanceId): BigDecimal.valueOf(1000)]

        AutoDefundPartnerConfig partnerConfig = AutoDefundPartnerConfig.builder()
            .partnerId(partnerId)
            .profileId(123L)
            .balanceIdToDefundCron(balanceIdToDefundCron)
            .balanceIdToRecipientId(balanceIdToRecipientId)
            .balanceIdToDefundThreshold(balanceIdToDefundThreshold)
            .build()

        doReturn(Collections.singletonList(partnerConfig)).when(partnersService).getAutoDefundPartners()

        when:
        serviceSpy.ensureAutoDefundTaskSchedulerRegistered(task)
        serviceSpy.ensureAutoDefundTaskSchedulerRegistered(task)

        then:
        verify(serviceSpy, times(1)).register(any()) // should be called exactly once
        verify(partnerAutoDefundMetrics, times(1)).incrementAutoDefundCronJobCreated(any(), any())
    }

    def "should not throw exception when getJobFor is called with non-auto-defund task"() {
        given:
        BaseTask nonAutoDefundTask = new BaseTask().setType("TaskJob|SomeOtherCronJob")

        when:
        def result = service.getJobFor(nonAutoDefundTask)

        then:
        notThrown(NumberFormatException)
        result == null
    }

    def "should not throw exception when task type has no hash separator"() {
        given:
        BaseTask malformedTask = new BaseTask().setType("TaskJob|TriggerBalanceAutoDefundFlowCronJob")

        when:
        def result = service.getJobFor(malformedTask)

        then:
        notThrown(NumberFormatException)
        result == null
    }

    def "should not throw exception when task type has empty balanceId"() {
        given:
        BaseTask malformedTask = new BaseTask().setType("TaskJob|TriggerBalanceAutoDefundFlowCronJob#partner-123_")

        when:
        def result = service.getJobFor(malformedTask)

        then:
        notThrown(NumberFormatException)
        result == null
    }

    def "should not throw exception when task type has non-numeric balanceId"() {
        given:
        BaseTask malformedTask = new BaseTask().setType("TaskJob|TriggerBalanceAutoDefundFlowCronJob#partner-123_abc")

        when:
        def result = service.getJobFor(malformedTask)

        then:
        notThrown(NumberFormatException)
        result == null
    }

    def "should not throw exception when task type has empty partnerId"() {
        given:
        BaseTask malformedTask = new BaseTask().setType("TaskJob|TriggerBalanceAutoDefundFlowCronJob#_123")

        when:
        def result = service.getJobFor(malformedTask)

        then:
        notThrown(NumberFormatException)
        result == null
    }

    private static IBaseTask createTask(String partnerId, Long balanceId) {
        new BaseTask().setType("TaskJob|" + TriggerBalanceAutoDefundFlowCronJob.getUniqueNameFor(partnerId, balanceId))
    }

    private void jobIsCreatedAndInitialized(String partnerId, Long balanceId) {
        verify(partnerAutoDefundMetrics).incrementAutoDefundCronJobCreated(eq(partnerId), eq(balanceId))
        TriggerBalanceAutoDefundFlowCronJob activeTask = service.getJobFor(createTask(partnerId, balanceId)) as TriggerBalanceAutoDefundFlowCronJob
        assert(activeTask != null && activeTask.getUniqueName() == TriggerBalanceAutoDefundFlowCronJob.getUniqueNameFor(partnerId, balanceId))
    }
}
