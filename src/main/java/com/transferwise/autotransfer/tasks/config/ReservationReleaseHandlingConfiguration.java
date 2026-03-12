package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseHoldLimitBreachTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.event.v2.ReservationReleaseEvent;
import com.wise.balance.interfaces.vo.BalanceLedgerEntryValue;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class ReservationReleaseHandlingConfiguration {
    private static final String TRANSFER_CHANNEL = "TRANSFER";

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final GetExcessMoney getExcessMoney;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
    private final GetGroupLimit getGroupLimit;

    @Bean
    public MessageBucket<String, byte[]> reservationReleaseToMoveGroupExcessFundsWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "reservationReleaseToMoveGroupExcessFunds",
            KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC,
            ReservationReleaseEvent.class,
            this::isEligibleForGroupExcessFundsCheck,
            this::movementEventToMoveGroupExcessFundsTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> reservationReleaseToHoldLimitRemediationWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
                wkpDsl,
                "reservationReleaseToHoldLimitRemediation",
                KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC,
                ReservationReleaseEvent.class,
                this::shouldStartHoldLimitRemediation,
                this::reservationReleaseEventToHoldLimitRemediationTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> reservationReleaseToCloseLaunchpadTaskWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
                wkpDsl,
                "reservationReleaseToCloseLaunchpadTask",
                KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC,
                ReservationReleaseEvent.class,
                this::shouldCloseHoldLimitBreachTask,
                this::reservationReleaseEventToCloseLaunchpadTaskParamProvider
        );
    }

    // HOLD LIMIT REMEDIATION
    private boolean shouldStartHoldLimitRemediation(ReservationReleaseEvent event) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(event.getProfileId());
        return excessMoney.isPresent()
            && excessMoney.get().getTriggeredRule().getLimitCurrency() == SiteCurrency.MYR
            && !isRefundToSenderReservationRelease(event);
    }

    private boolean isRefundToSenderReservationRelease(ReservationReleaseEvent event) {
        Optional<HoldLimitBreach> maybeHoldLimitBreachTask = holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(event.getTransactionId());
        return maybeHoldLimitBreachTask.isPresent()
            && maybeHoldLimitBreachTask.get().getClosingReason() != null
            && (maybeHoldLimitBreachTask.get().getClosingReason().equals(HoldLimitBreachClosingReason.REFUND_TO_SENDER));
    }

    private WkpTwTaskParams<Object> reservationReleaseEventToHoldLimitRemediationTaskParamProvider(ReservationReleaseEvent event) {
        return WkpTwTaskParams.builder()
                .taskType(TaskType.START_HOLD_LIMIT_REMEDIATION.name())
                .uniqueId(holdLimitRemediationIdProviderWkp(event))
                .taskPayload(getStartHoldLimitRemediationCommandFromReservationReleaseEvent(event))
                .build();
    }

    private UUID holdLimitRemediationIdProviderWkp(ReservationReleaseEvent event) {
        return UUID.nameUUIDFromBytes(("hold-limit-remediation-reservation-release" + event.getStepId()).getBytes());
    }

    private Optional<StartHoldLimitRemediationCommand> getStartHoldLimitRemediationCommandFromReservationReleaseEvent(ReservationReleaseEvent event) {
        if (!(event.getTarget() instanceof BalanceLedgerEntryValue target)) {
            return Optional.empty();
        }

        String reservationIdempotencyId = "reservation-release-event-" + event.getTransactionId();

        return Optional.of(new StartHoldLimitRemediationCommand(
                event.getProfileId(),
                event.getTarget().getAmount().getValue(),
                event.getTarget().getAmount().getCurrency(),
                TRANSFER_CHANNEL.equals(event.getChannel().getName()) ? Long.valueOf(event.getChannel().getReferenceId()) : null,
                target.getBalanceId(),
                target.getGroupId(),
                reservationIdempotencyId
            ));
    }

    // CLOSE LAUNCHPAD TASK
    private boolean shouldCloseHoldLimitBreachTask(ReservationReleaseEvent event) {
        Optional<HoldLimitBreach> maybeHoldLimitBreachTask = holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(event.getTransactionId());
        return maybeHoldLimitBreachTask.isPresent() && maybeHoldLimitBreachTask.get().getClosedAt() == null;
    }

    private WkpTwTaskParams<Object> reservationReleaseEventToCloseLaunchpadTaskParamProvider(ReservationReleaseEvent event) {
        return WkpTwTaskParams.builder()
                .taskType(TaskType.CLOSE_LAUNCHPAD_TASK.name())
                .uniqueId(closeLaunchpadTaskIdProviderWkp(event))
                .taskPayload(getCloseLaunchpadTaskCommandFromReservationReleaseEvent(event))
                .build();
    }

    private Optional<CloseHoldLimitBreachTaskCommand> getCloseLaunchpadTaskCommandFromReservationReleaseEvent(ReservationReleaseEvent event) {
        Optional<HoldLimitBreach> maybeHoldLimitBreach = holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(event.getTransactionId());
        return maybeHoldLimitBreach.map(holdLimitBreach -> new CloseHoldLimitBreachTaskCommand(
                holdLimitBreach.getId(),
                HoldLimitBreachClosingReason.RESERVATION_RELEASED));
    }

    private UUID closeLaunchpadTaskIdProviderWkp(ReservationReleaseEvent event) {
        return UUID.nameUUIDFromBytes(("close-launchpad-task-" + event.getStepId()).getBytes());
    }

    // MOVE GROUP EXCESS FUNDS
    private boolean isEligibleForGroupExcessFundsCheck(ReservationReleaseEvent event) {
        Long profileId = event.getProfileId();
        Long balanceId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getBalanceId()
            : null;
        Long groupId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getGroupId()
            : null;
        return getGroupLimit.hasGroupExcessFunds(profileId, balanceId, groupId);
    }

    private WkpTwTaskParams<Object> movementEventToMoveGroupExcessFundsTaskParamProvider(ReservationReleaseEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.MOVE_GROUP_EXCESS_FUND.name())
            .uniqueId(moveGroupExcessFundsEventIdProviderWkp(event))
            .taskPayload(getMoveGroupExcessFundCommandFromReservationReleaseEvent(event))
            .build();
    }

    private UUID moveGroupExcessFundsEventIdProviderWkp(ReservationReleaseEvent event) {
        return UUID.nameUUIDFromBytes(("move-group-excess-funds-" + event.getStepId()).getBytes());
    }

    private MoveGroupExcessFundCommand getMoveGroupExcessFundCommandFromReservationReleaseEvent(ReservationReleaseEvent event) {
        Long balanceId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getBalanceId()
            : null;
        Long groupId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getGroupId()
            : null;
        return new MoveGroupExcessFundCommand(event.getProfileId(), balanceId, groupId);
    }
}
