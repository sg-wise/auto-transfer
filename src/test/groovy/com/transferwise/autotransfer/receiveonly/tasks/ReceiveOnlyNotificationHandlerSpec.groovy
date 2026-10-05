package com.transferwise.autotransfer.receiveonly.tasks

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.payin.PayinClientException
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.model.notification.AmountInformationPayload
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.profile.interfaces.Profile
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferAttributeDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.wise.balance.interfaces.vo.ChannelValue
import org.slf4j.LoggerFactory
import org.springframework.web.reactive.function.client.WebClientResponseException
import spock.lang.Specification

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto

class ReceiveOnlyNotificationHandlerSpec extends Specification {

    private static final long DEPOSIT_TRANSFER_ID = 123L

    private INotificationServiceClient notificationClient = Mock()
    private PayinServiceClient payinServiceClient = Mock()
    private ProfileClient profileClient = Stub() {
        getProfileById(_) >> Stub(Profile)
    }
    private TransferClient transferClient = Stub()
    private ReceiveOnlyNotificationHandler handler =
            new ReceiveOnlyNotificationHandler(notificationClient, payinServiceClient, profileClient, transferClient)

    def "cancellation notification carries the sender name payin-service returns for a bank deposit"() {
        given:
            payinServiceClient.getSenderName(DEPOSIT_TRANSFER_ID) >> Optional.of("Rich guy")
        when:
            handler.sendInvalidAmountCancellationNotification(aBankDepositEvent(), aBankDepositTransfer(), "maximum", aLimit())
        then:
            1 * notificationClient.sendNotification({ CreateMessageCommand it -> it.payload.senderName == "Rich guy" })
    }

    def "cancellation notification is still sent, without a sender name, when the sender name lookup fails"() {
        given:
            payinServiceClient.getSenderName(DEPOSIT_TRANSFER_ID) >> { throw failure }
        when:
            handler.sendInvalidAmountCancellationNotification(aBankDepositEvent(), aBankDepositTransfer(), "maximum", aLimit())
        then:
            1 * notificationClient.sendNotification({ CreateMessageCommand it -> it.payload.senderName == "" })
        where:
            failure << [
                    payinFailure(503),
                    payinFailure(403),
                    new IllegalStateException("service call deadline exceeded")
            ]
    }

    def "a rejected sender name lookup is logged as an error and any other failure as a warning"() {
        given:
            payinServiceClient.getSenderName(DEPOSIT_TRANSFER_ID) >> { throw failure }
            def handlerLogger = (Logger) LoggerFactory.getLogger(ReceiveOnlyNotificationHandler)
            def appender = new ListAppender<ILoggingEvent>()
            appender.start()
            handlerLogger.addAppender(appender)
        when:
            handler.sendInvalidAmountCancellationNotification(aBankDepositEvent(), aBankDepositTransfer(), "maximum", aLimit())
        then:
            appender.list.find { it.formattedMessage.contains("sender name lookup") || it.formattedMessage.contains("get sender name") }
                    ?.level == level
        cleanup:
            handlerLogger.detachAppender(appender)
        where:
            failure                                          || level
            payinFailure(403)                                || Level.ERROR
            payinFailure(404)                                || Level.ERROR
            payinFailure(429)                                || Level.WARN
            payinFailure(503)                                || Level.WARN
            new IllegalStateException("deadline exceeded")   || Level.WARN
    }

    private static payinFailure(int status) {
        return new PayinClientException(WebClientResponseException.create(status, "status ${status}", null, null, null))
    }

    private static aBankDepositEvent() {
        def depositEvent = EventFactory.aDepositEvent()
        depositEvent.setChannel(new ChannelValue("TRANSFER", String.valueOf(DEPOSIT_TRANSFER_ID)))
        return depositEvent
    }

    private static aBankDepositTransfer() {
        def bankDepositAttribute = new TransferAttributeDto(
                type: TransferAttributeType.INITIATION_FLOW.name(),
                value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
        return aTransferDto(DEPOSIT_TRANSFER_ID, RequestStateName.TRANSFERRED, Set.of(bankDepositAttribute))
    }

    private static aLimit() {
        return AmountInformationPayload.builder().amount(BigDecimal.valueOf(10000)).currency("USD").build()
    }
}
