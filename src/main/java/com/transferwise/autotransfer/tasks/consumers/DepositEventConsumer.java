package com.transferwise.autotransfer.tasks.consumers;

import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.persistence.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.ITasksService.AddTaskRequest;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
@Slf4j
public class DepositEventConsumer extends KafkaToTaskConsumer<DepositEvent> {

    private final ExcessMoneyConditionService excessMoneyConditionService;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public String getTopicName() {
        return KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC;
    }

    @Override
    public Class<DepositEvent> getMessageType() {
        return DepositEvent.class;
    }

    @Override
    public boolean filterAndTransform(DepositEvent event, ConsumerRecord<String, String> record,
        AddTaskRequest taskRequest) {
        if (profileHasExcessMoney(event.getProfileId(), event.getTarget().getAmount().getCurrency())) {
            UUID taskId = UUID.randomUUID();
            log.info("[DepositEventConsumer] Handling deposit event with step id {} for profile {} task {}",
                event.getStepId(), event.getProfileId(), taskId);
            taskRequest.setData(getExcessMoneyCheckCommandByteArray(getExcessMoneyCheckCommandFromDepositEvent(event)))
                .setTaskId(taskId)
                .setType(TaskType.EXCESS_MONEY_CHECK.name());
            // run in shadow mode - change this to true and remove old bean from DepositEventHandlingConfiguration
            return false;
        } else {
            return false;
        }
    }

    private byte[] getExcessMoneyCheckCommandByteArray(ExcessMoneyCheckCommand excessMoneyCheckCommand) {
        return jsonConverter.fromObject(excessMoneyCheckCommand).getBytes(StandardCharsets.UTF_8);
    }

    private ExcessMoneyCheckCommand getExcessMoneyCheckCommandFromDepositEvent(DepositEvent event) {
        SiteCurrency excessMoneyCheckCommandCurrency = event.getTarget().getAmount().getCurrency();
        return new ExcessMoneyCheckCommand(event.getProfileId(), excessMoneyCheckCommandCurrency, event.getCreationTime());
    }


    private boolean profileHasExcessMoney(Long profileId, SiteCurrency depositCurrency) {
        try {
            return !excessMoneyConditionService.getExcessMoneyList(profileId, depositCurrency).isEmpty();
        } catch (Exception ex) {
            log.error("Unable to check excess-money for profile {}: {}", profileId, ex.getMessage(), ex);
            return false;
        }
    }

}
