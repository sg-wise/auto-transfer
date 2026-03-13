package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.HoldLimitExcessMoneyEligibilityService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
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
    private final HoldLimitExcessMoneyEligibilityService holdLimitExcessMoneyEligibilityService;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
    private final GetExcessMoney getExcessMoney;
    private final ProfileService profileService;

    private static final String TRANSFER_CHANNEL = "TRANSFER";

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

    @Bean
    public MessageBucket<String, byte[]> movementEventToHoldLimitRemediationWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "movementEventHoldLimitRemediation",
            KafkaTopics.BALANCE_MONEY_MOVED_EVENT_TOPIC,
            MovementEvent.class,
            this::isEligibleForHoldLimitRemediation,
            this::holdLimitRemediationTaskParamProvider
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

    private boolean isEligibleForHoldLimitRemediation(MovementEvent event) {
        return !holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(event.getProfileId()).isEmpty()
            || holdLimitExcessMoneyEligibilityService.isDepositEligibleForHoldLimitRemediation(event.getProfileId(), event.getTarget().getAmount().getCurrency());
    }

    private WkpTwTaskParams<Object> movementEventToMoveGroupExcessFundsTaskParamProvider(MovementEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.MOVE_GROUP_EXCESS_FUND.name())
            .uniqueId(moveGroupExcessFundsEventIdProviderWkp(event))
            .taskPayload(getMoveGroupExcessFundCommandFromMovementEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> holdLimitRemediationTaskParamProvider(MovementEvent event) {
        if (getExcessMoney.exists(event.getProfileId())) {
            var command = getStartHoldLimitRemediationCommand(event);
            var profile = profileService.getProfileById(event.getProfileId());
            return WkpTwTaskParams.builder()
                .taskType(ExcessMoneyUtil.getRemediationTaskType(profile))
                .uniqueId(UUID.nameUUIDFromBytes(("hold-limit-remediation-" + event.getStepId()).getBytes()))
                .taskPayload(command)
                .build();
        }
        return WkpTwTaskParams.builder()
            .taskType(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name())
            .uniqueId(UUID.nameUUIDFromBytes(("reservation-release-" + event.getStepId()).getBytes()))
            .taskPayload(new HoldLimitReservationReleaseCommand(event.getProfileId(), HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT))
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

    private StartHoldLimitRemediationCommand getStartHoldLimitRemediationCommand(MovementEvent event) {
        BalanceLedgerEntryValue target = event.getTarget() instanceof BalanceLedgerEntryValue
            ? (BalanceLedgerEntryValue) event.getTarget()
            : null;

        String reservationIdempotencyId = "movement-event-" + event.getTransactionId();

        return new StartHoldLimitRemediationCommand(
            event.getProfileId(),
            event.getTarget().getAmount().getValue(),
            event.getTarget().getAmount().getCurrency(),
            TRANSFER_CHANNEL.equals(event.getChannel().getName()) ? Long.valueOf(event.getChannel().getReferenceId()) : null,
            target != null ? target.getBalanceId() : null,
            target != null ? target.getGroupId() : null,
            reservationIdempotencyId
        );
    }
}
