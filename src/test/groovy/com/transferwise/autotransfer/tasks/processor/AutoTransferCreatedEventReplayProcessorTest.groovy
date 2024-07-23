package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent
import com.transferwise.autotransfer.persistence.model.AutoTransfer
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository
import com.transferwise.autotransfer.receiveonly.tasks.AutoTransferCreatedEventReplayProcessor
import com.transferwise.autotransfer.service.messaging.KafkaHelper
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.tasks.domain.Task
import com.transferwise.transfer.api.RequestStateName
import spock.lang.Specification
import spock.lang.Subject

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto

class AutoTransferCreatedEventReplayProcessorTest extends Specification {

    @Subject
    AutoTransferCreatedEventReplayProcessor processor

    AutoTransferRepository autoTransferRepository = Mock(AutoTransferRepository)
    KafkaHelper kafkaHelper = Mock(KafkaHelper)
    TransferClient transferClient = Mock(TransferClient)
    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def setup() {
        processor = new AutoTransferCreatedEventReplayProcessor(autoTransferRepository, kafkaHelper, transferClient)
    }

    def "replay events when auto transfer is present works"() {
        given:
            def transferId = TestIdSequenceProvider.nextId
            def profileId = TestIdSequenceProvider.nextId
            def task = new Task(type: TaskType.REPLAY_AUTO_TRANSFER_CREATED_EVENT,
                    subType: transferId.toString())
            def depositEvent = EventFactory.aDepositEvent()
            def transfer = aTransferDto(transferId, RequestStateName.TRANSFERRED, null, 123L)
        when:
            processor.process(task)
        then:
            1 * autoTransferRepository.findFirstByTransferIdOrderByIdDesc(transferId) >> Optional.of(AutoTransfer
                    .builder()
                    .transferId(transferId)
                    .profileId(profileId)
                    .sourceEventType("BALANCE_DEPOSIT_EVENT").flowType("RECEIVE_ONLY_PAYOUT")
                    .sourceEventId("anything")
                    .sourceEventMetadata(jsonConverter.fromObject(depositEvent))
                    .build())
            1 * transferClient.findById(transferId) >> Optional.of(transfer)
            1 * kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, { AutoTransferCreatedEvent it -> {
                it.createdTransfer.id == transferId
                it.createdTransfer.quoteUuid == transfer.getQuoteUuid()
                it.createdTransfer.getTargetRecipientId() == transfer.getTargetRecipientId()
            }}, _)
    }
}
