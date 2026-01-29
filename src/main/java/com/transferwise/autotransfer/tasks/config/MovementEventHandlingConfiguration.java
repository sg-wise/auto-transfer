package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.wise.balance.interfaces.event.v2.MovementEvent;
import com.wise.balance.interfaces.vo.BalanceLedgerEntryValue;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class MovementEventHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final GetGroupLimit getGroupLimit;

    @Bean
    public MessageBucket<String, byte[]> movementEventToMoveGroupExcessFundsWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "movementEventMoveGroupExcessFunds",
            KafkaTopics.BALANCE_MONEY_MOVED_EVENT_TOPIC,
            MovementEvent.class,
            this::isEligibleForGroupExcessFundsCheck,
            this::movementEventToMoveGroupExcessFundsTaskParamProvider
        );
    }

    private boolean isEligibleForGroupExcessFundsCheck(MovementEvent movementEvent) {
        Long profileId = movementEvent.getProfileId();
        Long balanceId = movementEvent.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) movementEvent.getTarget()).getBalanceId()
            : null;
        Long groupId = movementEvent.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) movementEvent.getTarget()).getGroupId()
            : null;
        return getGroupLimit.hasGroupExcessFunds(profileId, balanceId, groupId);
    }

    private WkpTwTaskParams<Object> movementEventToMoveGroupExcessFundsTaskParamProvider(MovementEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.MOVE_GROUP_EXCESS_FUND.name())
            .uniqueId(moveGroupExcessFundsEventIdProviderWkp(event))
            .taskPayload(getMoveGroupExcessFundCommandFromMovementEvent(event))
            .build();
    }

    private UUID moveGroupExcessFundsEventIdProviderWkp(MovementEvent event) {
        return UUID.nameUUIDFromBytes(("move-group-excess-funds-" + event.getStepId()).getBytes());
    }

    private MoveGroupExcessFundCommand getMoveGroupExcessFundCommandFromMovementEvent(MovementEvent event) {
        Long balanceId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getBalanceId()
            : null;
        Long groupId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getGroupId()
            : null;
        return new MoveGroupExcessFundCommand(event.getProfileId(), balanceId, groupId);
    }
}
