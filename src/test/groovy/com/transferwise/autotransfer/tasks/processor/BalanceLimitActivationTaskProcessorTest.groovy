package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import spock.lang.Specification
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService


class BalanceLimitActivationTaskProcessorTest extends Specification {
    private ObjectMapper mapper = TestObjectMapper.instance
    private BalanceLimitActivationTaskProcessor processor
    TaskConfigurationHelper taskConfigurationHelper
    BalanceLimitService balanceLimitService

    def setup() {
        taskConfigurationHelper = Mock(TaskConfigurationHelper)
        balanceLimitService = Mock(BalanceLimitService)
        processor = new BalanceLimitActivationTaskProcessor(balanceLimitService, taskConfigurationHelper)
    }

    def "process processes BalanceWithdrawal Events"() {
        given:
            def profileId = 6L
            def event = EventFactory.WithdrawalEventBuilder.aWithdrawalEvent().withProfileId(profileId).build()
            byte[] eventBytes = mapper.writeValueAsBytes(event)
            def task = new Task(type: TaskType.BALANCE_LIMIT_ACTIVATION,
                data: eventBytes)
        when:
            processor.process(task)
        then:
            1 * balanceLimitService.mcaActivate(profileId)
            1 * taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(_) >> false
    }
}
