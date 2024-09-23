package com.transferwise.autotransfer.tasks.consumers;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.event.v2.WithdrawalEvent;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class WithdrawalEventConsumer extends KafkaToTaskConsumer<WithdrawalEvent> {

    private final BalanceLimitService balanceLimitService;
    private final JsonConverter jsonConverter =  DefaultJsonConverter.instance();

    @Override
    public String getTopicName() {
        return KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC;
    }

    @Override
    public Class<WithdrawalEvent> getMessageType() {
        return WithdrawalEvent.class;
    }

    @Override
    public boolean filterAndTransform(WithdrawalEvent event, ConsumerRecord<String, String> record, ITasksService.AddTaskRequest taskRequest) {
        if (shouldMcaActivateProfile(event.getProfileId())) {
            UUID taskId = UUID.randomUUID();
            log.info("[WithdrawalEventConsumer] Handling withdrawal event with step id {} for profile {} task {}",
                event.getProfileId(), event.getStepId(), taskId);
            taskRequest.setData(getBalanceLimitActivationCommandByteArray(getBalanceLimitActivationCommandFromWithdrawalEvent(event)))
                .setTaskId(taskId)
                .setType(TaskType.BALANCE_LIMIT_ACTIVATION.name())
                .setUniqueKey(event.getStepId().toString())
                .setSubType(event.getProfileId().toString());

            // run in shadow mode --> switch to true once verified that all events are being consumed
            return false;
        } else {
            return false;
        }
    }

    private byte[] getBalanceLimitActivationCommandByteArray(BalanceLimitActivationCommand balanceLimitActivationCommand) {
        return jsonConverter.fromObject(balanceLimitActivationCommand).getBytes(StandardCharsets.UTF_8);
    }

    private BalanceLimitActivationCommand getBalanceLimitActivationCommandFromWithdrawalEvent(WithdrawalEvent event) {
        return new BalanceLimitActivationCommand(event.getProfileId());
    }

    boolean shouldMcaActivateProfile(Long profileId) {
        return balanceLimitService.shouldMcaActivate(profileId);
    }

}
