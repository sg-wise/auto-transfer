package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.holdlimit.AutoConversion
import com.transferwise.autotransfer.holdlimit.CreateTransferFromBalanceReservation
import com.transferwise.autotransfer.holdlimit.HoldLimitActionCompletedEventPublisher
import com.transferwise.autotransfer.holdlimit.HoldLimitRefundService
import com.transferwise.autotransfer.holdlimit.model.HoldLimitActionCompletedEvent
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionResult
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundResult
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationCommand
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationResult
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class HoldLimitTaskProcessorEventPublishingSpec extends Specification {

    private static final Long PROFILE_ID = 123L

    JsonConverter jsonConverter = DefaultJsonConverter.instance()
    HoldLimitActionCompletedEventPublisher eventPublisher = Mock()

    def "transfer from balance reservation processor publishes completion event on success"() {
        given:
            def recipientId = 456L
            def balanceReservationId = 789L
            def transferId = 987L
            def taskId = UUID.randomUUID()
            def command = new HoldLimitTransferFromBalanceReservationCommand(PROFILE_ID, recipientId, balanceReservationId)
            def createTransferFromBalanceReservation = Mock(CreateTransferFromBalanceReservation)
            def processor = new HoldLimitTransferFromBalanceReservationTaskProcessor(createTransferFromBalanceReservation, eventPublisher)
            def task = task(taskId, command)

        when:
            def result = processor.process(task)

        then:
            1 * createTransferFromBalanceReservation.execute(PROFILE_ID, recipientId, balanceReservationId, taskId) >>
                Optional.of(new HoldLimitTransferFromBalanceReservationResult(transferId))
            1 * eventPublisher.publish({ HoldLimitActionCompletedEvent event ->
                event.eventId() == taskId &&
                    event.profileId() == PROFILE_ID &&
                    event.taskId() == taskId &&
                    event.completedAt() != null &&
                    event.action() == HoldLimitActionCompletedEvent.Action.TRANSFER_FROM_BALANCE_RESERVATION &&
                    event.details() instanceof HoldLimitActionCompletedEvent.TransferFromBalanceReservationCompletedDetails &&
                    event.details().recipientId() == recipientId &&
                    event.details().balanceReservationId() == balanceReservationId &&
                    event.details().transferId() == transferId
            })
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "transfer from balance reservation processor skips completion event when no transfer is available"() {
        given:
            def taskId = UUID.randomUUID()
            def command = new HoldLimitTransferFromBalanceReservationCommand(PROFILE_ID, 456L, 789L)
            def createTransferFromBalanceReservation = Mock(CreateTransferFromBalanceReservation)
            def processor = new HoldLimitTransferFromBalanceReservationTaskProcessor(createTransferFromBalanceReservation, eventPublisher)
        when:
            def result = processor.process(task(taskId, command))
        then:
            1 * createTransferFromBalanceReservation.execute(PROFILE_ID, 456L, 789L, taskId) >> Optional.empty()
            0 * eventPublisher.publish(_)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "auto conversion processor publishes completion event on success"() {
        given:
            def userId = 321L
            def sourceBalanceId = 654L
            def amount = BigDecimal.valueOf(10.5)
            def sourceCurrency = SiteCurrency.USD
            def targetCurrency = SiteCurrency.EUR
            def transferId = "12345"
            def quoteId = "quote-123"
            def conversionId = 111L
            def taskId = UUID.randomUUID()
            def command = new HoldLimitAutoConversionCommand(PROFILE_ID, userId, sourceBalanceId, amount, sourceCurrency, targetCurrency, transferId)
            def autoConversion = Mock(AutoConversion)
            def processor = new HoldLimitAutoConversionTaskProcessor(autoConversion, eventPublisher)
            def task = task(taskId, command)

        when:
            def result = processor.process(task)

        then:
            1 * autoConversion.execute(command, taskId) >> new HoldLimitAutoConversionResult(quoteId, conversionId)
            1 * eventPublisher.publish({ HoldLimitActionCompletedEvent event ->
                event.eventId() == taskId &&
                    event.profileId() == PROFILE_ID &&
                    event.taskId() == taskId &&
                    event.completedAt() != null &&
                    event.action() == HoldLimitActionCompletedEvent.Action.AUTO_CONVERSION &&
                    event.details() instanceof HoldLimitActionCompletedEvent.AutoConversionCompletedDetails &&
                    event.details().userId() == userId &&
                    event.details().sourceBalanceId() == sourceBalanceId &&
                    event.details().sourceAmount() == amount &&
                    event.details().sourceCurrency() == sourceCurrency &&
                    event.details().targetCurrency() == targetCurrency &&
                    event.details().quoteId() == quoteId &&
                    event.details().conversionId() == conversionId &&
                    event.details().transferId() == transferId
            })
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "refund processor publishes completion event on success"() {
        given:
            def transferIdToRefund = 987L
            def balanceReservationId = 654L
            def withdrawalTransactionId = 111L
            def taskId = UUID.randomUUID()
            def command = new HoldLimitRefundCommand(PROFILE_ID, transferIdToRefund, balanceReservationId)
            def refundService = Mock(HoldLimitRefundService)
            def processor = new HoldLimitRefundTaskProcessor(refundService, eventPublisher)
            def task = task(taskId, command)

        when:
            def result = processor.process(task)

        then:
            1 * refundService.refund(command) >> new HoldLimitRefundResult(withdrawalTransactionId)
            1 * eventPublisher.publish({ HoldLimitActionCompletedEvent event ->
                event.eventId() == taskId &&
                    event.profileId() == PROFILE_ID &&
                    event.taskId() == taskId &&
                    event.completedAt() != null &&
                    event.action() == HoldLimitActionCompletedEvent.Action.REFUND &&
                    event.details() instanceof HoldLimitActionCompletedEvent.RefundCompletedDetails &&
                    event.details().transferIdToRefund() == transferIdToRefund &&
                    event.details().balanceReservationId() == balanceReservationId &&
                    event.details().withdrawalTransactionId() == withdrawalTransactionId
            })
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "processor does not publish completion event when processing fails"() {
        given:
            def taskId = UUID.randomUUID()
            def command = new HoldLimitRefundCommand(PROFILE_ID, 987L, 654L)
            def refundService = Mock(HoldLimitRefundService)
            def processor = new HoldLimitRefundTaskProcessor(refundService, eventPublisher)
            def task = task(taskId, command)

        when:
            def result = processor.process(task)

        then:
            1 * refundService.refund(command) >> { throw new RuntimeException("failed") }
            0 * eventPublisher.publish(_)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }

    private Task task(UUID taskId, Object command) {
        Mock(Task) {
            getId() >> taskId
            getData() >> jsonConverter.fromObject(command)
        }
    }
}
