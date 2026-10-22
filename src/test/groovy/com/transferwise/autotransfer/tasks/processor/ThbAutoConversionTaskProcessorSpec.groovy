package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.infrastructure.service.thbautoconversion.ThbAutoConversion
import com.transferwise.autotransfer.infrastructure.service.thbautoconversion.ThbAutoConversion.ConversionResult
import com.transferwise.autotransfer.model.FetLinkableDepositCreatedEvent
import com.transferwise.autotransfer.model.ThbAutoConversionCommand
import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification
import java.time.Instant

class ThbAutoConversionTaskProcessorSpec extends Specification {

    ThbAutoConversionTaskProcessor processor
    ThbAutoConversion thbAutoConversion = Mock()
    IKafkaHelper kafkaHelper = Mock()
    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def setup() {
        processor = new ThbAutoConversionTaskProcessor(thbAutoConversion, kafkaHelper)
    }

    def "process delegates to ThbAutoConversion and returns DONE on success"() {
        given:
            def profileId = 123L
            def userId = 456L
            def sourceBalanceId = 789L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.USD
            def taskId = UUID.randomUUID()
            def transferId = "12345"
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
                cmd.currency() == currency
            }, taskId)
            0 * kafkaHelper._
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "process returns COMMIT_AND_RETRY when exception occurs"() {
        given:
            def command = new ThbAutoConversionCommand(123L, 456L, 789L, BigDecimal.TEN, SiteCurrency.USD, "12345")
            def task = Mock(Task) {
                getData() >> jsonConverter.fromObject(command)
                getId() >> UUID.randomUUID()
            }
        when:
            def result = processor.process(task)
        then:
            1 * thbAutoConversion.execute(_, _) >> { throw new RuntimeException("Connection error") }
            0 * kafkaHelper._
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }

    def "completed conversion publishes the deposit event"() {
        given:
            def command = new ThbAutoConversionCommand(123L, 456L, 789L, BigDecimal.TEN,
                SiteCurrency.USD, "12345", 987L, Instant.parse("2026-10-14T06:44:07Z"))
            def taskId = UUID.randomUUID()
            def task = Mock(Task) {
                getData() >> jsonConverter.fromObject(command)
                getId() >> taskId
            }
        when:
            def result = processor.process(task)
        then:
            1 * thbAutoConversion.execute(_, _) >> new ConversionResult(555L, new BigDecimal("370.00"), SiteCurrency.THB)
            1 * kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_FET_LINKABLE_DEPOSIT_CREATED,
                { FetLinkableDepositCreatedEvent event ->
                    event.depositStepId() == 987L && event.conversionId() == 555L &&
                        event.convertedAmount() == new BigDecimal('370.00') && event.convertedCurrency() == 'THB'
                }, '987', taskId)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "completed conversion task is retried when event publication fails"() {
        given:
            def command = new ThbAutoConversionCommand(123L, 456L, 789L, BigDecimal.TEN,
                SiteCurrency.USD, "12345", 987L, Instant.parse("2026-10-14T06:44:07Z"))
            def taskId = UUID.randomUUID()
            def task = Mock(Task) {
                getData() >> jsonConverter.fromObject(command)
                getId() >> taskId
            }
        when:
            def result = processor.process(task)
        then:
            1 * thbAutoConversion.execute(_, taskId) >> new ConversionResult(555L, new BigDecimal("370.00"), SiteCurrency.THB)
            1 * kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_FET_LINKABLE_DEPOSIT_CREATED,
                _ as FetLinkableDepositCreatedEvent, '987', taskId) >> { throw new RuntimeException("Outbox unavailable") }
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
