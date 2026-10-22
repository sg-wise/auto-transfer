package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.thbautoconversion.ThbAutoConversion;
import com.transferwise.autotransfer.infrastructure.service.thbautoconversion.ThbAutoConversion.ConversionResult;
import com.transferwise.autotransfer.model.FetLinkableDepositCreatedEvent;
import com.transferwise.autotransfer.model.ThbAutoConversionCommand;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ThbAutoConversionTaskProcessor implements ISyncTaskProcessor {

    private final ThbAutoConversion thbAutoConversion;
    private final IKafkaHelper kafkaHelper;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        ThbAutoConversionCommand command;
        ConversionResult result;
        try {
            command = jsonConverter.toObject(iTask.getData(), ThbAutoConversionCommand.class);

            log.info("[ThbAutoConversionTaskProcessor] processing ThbAutoConversionCommand for profileId: {}, sourceBalanceId: {}",
                command.profileId(), command.sourceBalanceId());

            result = thbAutoConversion.execute(command, iTask.getId());
        } catch (Exception ex) {
            log.error("Error occurred while processing ThbAutoConversionCommand. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }

        try {
            if (command.depositStepId() != null && command.depositEventTime() != null) {
                var event = FetLinkableDepositCreatedEvent.builder()
                    .profileId(command.profileId())
                    .depositStepId(command.depositStepId())
                    .depositEventTime(command.depositEventTime())
                    .depositTransferId(command.transferId())
                    .depositBalanceId(command.sourceBalanceId())
                    .depositAmount(command.amount())
                    .depositCurrency(command.currency().name())
                    .conversionId(result.conversionId())
                    .convertedAmount(result.convertedAmount())
                    .convertedCurrency(result.convertedCurrency().name())
                    .build();

                kafkaHelper.sendTransactionalJsonMessage(
                    KafkaTopics.AUTO_TRANSFER_OUT_FET_LINKABLE_DEPOSIT_CREATED,
                    event,
                    command.depositStepId().toString(),
                    iTask.getId());
            } else {
                log.warn("Converted legacy THB task {} without deposit metadata; no FET event published", iTask.getId());
            }
        } catch (Exception ex) {
            log.warn("Converted deposit step {} for profileId={}, but could not publish FET-linkable event; will retry task",
                command.depositStepId(), command.profileId(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
