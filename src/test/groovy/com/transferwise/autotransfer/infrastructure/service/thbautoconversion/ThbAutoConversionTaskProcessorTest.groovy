package com.transferwise.autotransfer.infrastructure.service.thbautoconversion

import com.transferwise.autotransfer.model.ThbAutoConversionCommand
import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import com.transferwise.autotransfer.tasks.processor.ThbAutoConversionTaskProcessor
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class ThbAutoConversionTaskProcessorTest extends Specification {

    private ThbAutoConversionTaskProcessor processor
    private ThbAutoConversion thbAutoConversion = Mock()
    private IKafkaHelper kafkaHelper = Mock()
    private JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def setup() {
        processor = new ThbAutoConversionTaskProcessor(thbAutoConversion, kafkaHelper)
    }

    def "process delegates to ThbAutoConversion with correct command and task id"() {
        given:
            def profileId = 100L
            def userId = 200L
            def sourceBalanceId = 300L
            def amount = new BigDecimal("500.00")
            def currency = SiteCurrency.GBP
            def transferId = "12345"
            def taskId = UUID.randomUUID()
            def command = new ThbAutoConversionCommand(profileId, userId, sourceBalanceId, amount, currency, transferId)
            def task = Mock(Task) {
                getData() >> jsonConverter.fromObject(command)
                getId() >> taskId
            }
        when:
            def result = processor.process(task)
        then:
            1 * thbAutoConversion.execute({ ThbAutoConversionCommand cmd ->
                cmd.profileId() == profileId &&
                cmd.userId() == userId &&
                cmd.sourceBalanceId() == sourceBalanceId &&
                cmd.amount() == amount &&
                cmd.currency() == currency &&
                cmd.transferId() == transferId
            }, taskId)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "process returns COMMIT_AND_RETRY when ThbAutoConversion throws RuntimeException"() {
        given:
            def command = new ThbAutoConversionCommand(101L, 201L, 301L, BigDecimal.TEN, SiteCurrency.USD, "12345")
            def task = Mock(Task) {
                getData() >> jsonConverter.fromObject(command)
                getId() >> UUID.randomUUID()
            }
        when:
            def result = processor.process(task)
        then:
            1 * thbAutoConversion.execute(_, _) >> { throw new RuntimeException("Balance service error") }
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }

    def "process returns COMMIT_AND_RETRY when ThbAutoConversion throws IllegalStateException"() {
        given:
            def command = new ThbAutoConversionCommand(102L, 202L, 302L, BigDecimal.TEN, SiteCurrency.GBP, "12345")
            def task = Mock(Task) {
                getData() >> jsonConverter.fromObject(command)
                getId() >> UUID.randomUUID()
            }
        when:
            def result = processor.process(task)
        then:
            1 * thbAutoConversion.execute(_, _) >> { throw new IllegalStateException("No active account found") }
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }

    def "process passes task id as idempotency UUID, not a new random UUID"() {
        given:
            def taskId = UUID.randomUUID()
            def command = new ThbAutoConversionCommand(103L, 203L, 303L, BigDecimal.ONE, SiteCurrency.EUR, "12345")
            def task = Mock(Task) {
                getData() >> jsonConverter.fromObject(command)
                getId() >> taskId
            }
        when:
            processor.process(task)
        then:
            1 * thbAutoConversion.execute(_, { UUID id -> id == taskId })
    }

    def "process returns COMMIT_AND_RETRY when command deserialization fails"() {
        given:
            def task = Mock(Task) {
                getData() >> "invalid-json".getBytes()
                getId() >> UUID.randomUUID()
            }
        when:
            def result = processor.process(task)
        then:
            0 * thbAutoConversion.execute(_, _)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }

    def "process handles null task data gracefully with COMMIT_AND_RETRY"() {
        given:
            def task = Mock(Task) {
                getData() >> null
                getId() >> UUID.randomUUID()
            }
        when:
            def result = processor.process(task)
        then:
            0 * thbAutoConversion.execute(_, _)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
