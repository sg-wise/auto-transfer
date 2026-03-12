package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.StopBalanceLimitExceed;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService;
import com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif.ShouldStartJpyLimitTrackingActivity;
import com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif.ShouldStopJpyLimitTrackingActivity;
import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingStopCommand;
import com.transferwise.autotransfer.model.StopBalanceLimitExceedCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand;
import com.transferwise.autotransfer.model.jpydefaultholdinglimitnotif.StartJpyLimitTrackingActivityCommand;
import com.transferwise.autotransfer.model.jpydefaultholdinglimitnotif.StopJpyLimitTrackingActivityCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.wise.balance.interfaces.event.v2.WithdrawalEvent;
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
public class WithdrawalEventHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final BalanceLimitService balanceLimitService;
    private final GetExcessMoney getExcessMoney;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
    private final StopBalanceLimitExceed stopBalanceLimitExceed;
    private final ShouldStartJpyLimitTrackingActivity shouldStartJpyLimitTrackingActivity;
    private final ShouldStopJpyLimitTrackingActivity shouldStopJpyLimitTrackingActivity;
    private final JpyLadUnusedFundsTrackingRecordService jpyLadUnusedFundsTrackingRecordService;

    @Bean
    public MessageBucket<String, byte[]> withdrawalEventTaskToMCAActivateWkpTaskMessageHandler(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToMcaActivate",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            evt -> balanceLimitService.shouldMcaActivate(evt.getProfileId()),
            this::withdrawalEventToMcaTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> withdrawalEventTaskToHoldLimitReservationReleaseMessageHandler(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToHoldLimitReservationRelease",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            evt -> shouldReleaseHoldLimitReservations(evt.getProfileId()),
            this::withdrawalEventToHoldLimitReservationReleaseParamProvider
        );
    }

    private boolean shouldReleaseHoldLimitReservations(Long profileId) {
        return !holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId).isEmpty() && !getExcessMoney.exists(profileId);
    }

    private WkpTwTaskParams<Object> withdrawalEventToHoldLimitReservationReleaseParamProvider(WithdrawalEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdrawal-to-hold-limit-reservation-release-" + event.getStepId()).getBytes()))
            .taskPayload(new HoldLimitReservationReleaseCommand(event.getProfileId(), HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT))
            .build();
    }

    private WkpTwTaskParams<Object> withdrawalEventToMcaTaskParamProvider(WithdrawalEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.BALANCE_LIMIT_ACTIVATION.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdrawal-to-mca-activate-" + event.getStepId()).getBytes()))
            .taskPayload(new BalanceLimitActivationCommand(event.getProfileId()))
            .build();
    }

    @Bean
    MessageBucket<String, byte[]> withdrawalEventTaskToStopBalanceLimitExcessCheckTaskMessageHandler(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToStopBalanceLimitExcess",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            evt -> stopBalanceLimitExceed.shouldStop(evt.getProfileId()),
            this::withdrawalEventToStopBalanceLimitExcessParamProvider
        );
    }

    private WkpTwTaskParams<Object> withdrawalEventToStopBalanceLimitExcessParamProvider(WithdrawalEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.STOP_BALANCE_LIMIT_EXCEED.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdrawal-to-stop-balance-limit-exceed" + event.getStepId()).getBytes()))
            .taskPayload(new StopBalanceLimitExceedCommand(event.getProfileId()))
            .build();
    }

    @Bean
    public MessageBucket<String, byte[]> withdrawalEventToStartJpyLimitTrackingActivityWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToStartJpyLimitTrackingActivity",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            event -> shouldStartJpyLimitTrackingActivity.execute(event.getProfileId()),
            this::withdrawalEventToStartJpyLimitTrackingActivityParamProvider
        );
    }

    private WkpTwTaskParams<Object> withdrawalEventToStartJpyLimitTrackingActivityParamProvider(WithdrawalEvent event) {
        StartJpyLimitTrackingActivityCommand command = new StartJpyLimitTrackingActivityCommand(event.getProfileId(), event.getCreationTime(), event.getTransactionId(), event.getStepId());

        return WkpTwTaskParams.builder()
            .taskType(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdraw-start-jpy-limit-limit-tracking-activity" + event.getStepId()).getBytes()))
            .taskPayload(command)
            .build();
    }

    @Bean
    public MessageBucket<String, byte[]> withdrawalEventToStopJpyLimitTrackingActivityWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToStopJpyLimitTrackingActivity",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            event -> shouldStopJpyLimitTrackingActivity.execute(event.getProfileId()),
            this::withdrawalEventToStopJpyLimitTrackingActivityParamProvider
        );
    }

    private WkpTwTaskParams<Object> withdrawalEventToStopJpyLimitTrackingActivityParamProvider(WithdrawalEvent event) {
        StopJpyLimitTrackingActivityCommand command = new StopJpyLimitTrackingActivityCommand(event.getProfileId(), event.getCreationTime());

        return WkpTwTaskParams.builder()
            .taskType(TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdraw-stop-jpy-limit-limit-tracking-activity" + event.getStepId()).getBytes()))
            .taskPayload(command)
            .build();
    }

    @Bean
    public MessageBucket<String, byte[]> withdrawalEventToStopJpyLadUnusedFundsTrackingWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "withdrawalEventToStopJpyLadUnusedFundsTracking",
            KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC,
            WithdrawalEvent.class,
            event -> jpyLadUnusedFundsTrackingRecordService.hasOpenTracking(event.getProfileId()),
            this::withdrawalEventToStopJpyLadUnusedFundsTrackingParamProvider
        );
    }

    private WkpTwTaskParams<Object> withdrawalEventToStopJpyLadUnusedFundsTrackingParamProvider(WithdrawalEvent event) {
        JpyLadUnusedFundsTrackingStopCommand command = new JpyLadUnusedFundsTrackingStopCommand(
            event.getProfileId(),
            JpyLadUnusedFundsTrackingStopCommand.StopReason.FUNDS_USED
        );

        return WkpTwTaskParams.builder()
            .taskType(TaskType.STOP_JPY_LAD_UNUSED_FUNDS_TRACKING.name())
            .uniqueId(UUID.nameUUIDFromBytes(("withdrawal-stop-jpy-lad-unused-funds-tracking-" + event.getStepId()).getBytes()))
            .taskPayload(command)
            .build();
    }
}
