package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskRecordService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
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
    private final LaunchpadTaskRecordService launchpadTaskRecordService;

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
                this::shouldCloseLaunchpadTask,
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
        Optional<LaunchpadTask> maybeLaunchpadTask = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(event.getTransactionId());
        return maybeLaunchpadTask.isPresent()
            && maybeLaunchpadTask.get().getClosingReason() != null
            && (maybeLaunchpadTask.get().getClosingReason().equals(LaunchpadTaskClosingReason.REFUND_TO_SENDER));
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
                reservationIdempotencyId,
                false)
            );
    }

    // CLOSE LAUNCHPAD TASK
    private boolean shouldCloseLaunchpadTask(ReservationReleaseEvent event) {
        Optional<LaunchpadTask> maybeLaunchpadTask = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(event.getTransactionId());
        return maybeLaunchpadTask.isPresent() && maybeLaunchpadTask.get().getClosedAt() == null;
    }

    private WkpTwTaskParams<Object> reservationReleaseEventToCloseLaunchpadTaskParamProvider(ReservationReleaseEvent event) {
        return WkpTwTaskParams.builder()
                .taskType(TaskType.CLOSE_LAUNCHPAD_TASK.name())
                .uniqueId(closeLaunchpadTaskIdProviderWkp(event))
                .taskPayload(getCloseLaunchpadTaskCommandFromReservationReleaseEvent(event))
                .build();
    }

    private Optional<CloseLaunchpadTaskCommand> getCloseLaunchpadTaskCommandFromReservationReleaseEvent(ReservationReleaseEvent event) {
        Optional<LaunchpadTask> maybeLaunchpadTask = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(event.getTransactionId());
        return maybeLaunchpadTask.map(launchpadTask -> new CloseLaunchpadTaskCommand(
                launchpadTask.getId(),
                LaunchpadTaskClosingReason.RESERVATION_RELEASED));
    }

    private UUID closeLaunchpadTaskIdProviderWkp(ReservationReleaseEvent event) {
        return UUID.nameUUIDFromBytes(("close-launchpad-task-" + event.getStepId()).getBytes());
    }
}
