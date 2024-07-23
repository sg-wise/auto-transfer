package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.service.messaging.KafkaHelper;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_CHANNEL;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_CHANNEL_REFERENCE;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_STEP_ID;

@Slf4j
@Component
@RequiredArgsConstructor
public class AutoTransferCreatedEventReplayProcessor implements ISyncTaskProcessor {

    private final AutoTransferRepository autoTransferRepository;
    private final KafkaHelper kafkaHelper;
    private final TransferClient transferClient;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask task) {
        var transferId = Long.valueOf(task.getSubType());
        var transfer = autoTransferRepository.findFirstByTransferIdOrderByIdDesc(transferId);
        if (transfer.isPresent()) {
            var depositEvent = jsonConverter.toObject(transfer.get().getSourceEventMetadata(), DepositEvent.class);
            transferClient.findById(transferId).ifPresent(t -> {
                var event = createAutoTransferCreatedEvent(depositEvent, t);
                kafkaHelper.sendTransactionalJsonMessage(
                    KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED,
                    event,
                    event.getEventId()
                );
                log.info("[AutoTransferCreatedEventReplayProcessor] Replayed event for transferId={}", task.getSubType());
            });
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }
        log.info("[AutoTransferCreatedEventReplayProcessor] Unable to find auto-transfer for transferId={}", task.getSubType());
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }

    private AutoTransferCreatedEvent createAutoTransferCreatedEvent(DepositEvent depositEvent, TransferDto transferDto) {
        return AutoTransferCreatedEvent
            .builder()
            .eventId(UUID.nameUUIDFromBytes(("auto-transfer-created-replay-" + depositEvent.getStepId()).getBytes()).toString())
            .profileId(depositEvent.getProfileId())
            .source(
                AutoTransferCreatedEvent.Source
                    .builder()
                    .sourceType(AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT)
                    .sourceMetadata(
                        Map.of(
                            DEPOSIT_EVENT_STEP_ID, depositEvent.getStepId().toString(),
                            DEPOSIT_EVENT_CHANNEL, depositEvent.getChannel().getName(),
                            DEPOSIT_EVENT_CHANNEL_REFERENCE,
                            depositEvent.getChannel().getReferenceId()
                        ))
                    .build())
            .createdTransfer(
                AutoTransferCreatedEvent.CreatedTransfer
                    .builder()
                    .id(transferDto.getId())
                    .quoteUuid(transferDto.getQuoteUuid())
                    .sourceCurrency(transferDto.getSourceCurrency())
                    .targetCurrency(transferDto.getTargetCurrency())
                    .targetRecipientId(transferDto.getTargetRecipientId())
                    .build())
            .build();
    }
}
