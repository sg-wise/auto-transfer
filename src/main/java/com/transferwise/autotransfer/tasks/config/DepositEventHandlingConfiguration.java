package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.config.NearHoldLimit;
import com.transferwise.autotransfer.infrastructure.service.HoldLimitExcessMoneyEligibilityService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit;
import com.transferwise.autotransfer.infrastructure.service.ineligibledepositautorefund.IneligibleDepositShouldAutoRefund;
import com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif.ShouldStartJpyLimitTrackingActivity;
import com.transferwise.autotransfer.tasks.processor.ThbAutoConversionTaskProcessor;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.model.NearHoldLimitCommand;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.ThbAutoConversionCommand;
import com.transferwise.autotransfer.model.jpydefaultholdinglimitnotif.StartJpyLimitTrackingActivityCommand;
import com.transferwise.autotransfer.receiveonly.tasks.AutoTransferCreatedEventReplayProcessor;
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositTaskProcessor;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.vo.BalanceLedgerEntryValue;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.tasks.TaskType.REPLAY_AUTO_TRANSFER_CREATED_EVENT;
import static com.transferwise.autotransfer.util.BorderlessDepositUtil.getTransferIdFromDepositEvent;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class DepositEventHandlingConfiguration {

    private static final String TRANSFER_CHANNEL = "TRANSFER";
    private static final String TH_MCA_ENABLED = "TH_MCA_ENABLED";
    private static final LocalDate THAILAND_MCA_ONBOARDING_CLOSURE_DATE = LocalDate.of(2026, 1, 21);
    private static final TransferAttributeDto INITIATION_FLOW_BALANCE_INCOMING_DEPOSIT = TransferAttributeDto.builder()
        .type(TransferAttributeType.INITIATION_FLOW.name())
        .value(TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
        .build();
    private static final TransferAttributeDto INITIATION_FLOW_EXTERNAL_API = TransferAttributeDto.builder()
        .type(TransferAttributeType.INITIATION_FLOW.name())
        .value(TransferAttributeValue.EXTERNAL_API.name())
        .build();

    private static final TransferAttributeDto INITIATION_FLOW_WISE_ACCOUNT_CHECKOUT = TransferAttributeDto.builder()
        .type(TransferAttributeType.INITIATION_FLOW.name())
        .value(TransferAttributeValue.WISE_ACCOUNT_CHECKOUT.name())
        .build();

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final HoldLimitExcessMoneyEligibilityService holdLimitExcessMoneyEligibilityService;
    private final NearHoldLimit nearHoldLimit;
    private final ShouldStartJpyLimitTrackingActivity shouldStartJpyLimitTrackingActivity;
    private final IneligibleDepositShouldAutoRefund ineligibleDepositShouldAutoRefund;
    private final GetGroupLimit getGroupLimit;
    private final ProfileService profileService;
    private final TransferClient transferClient;
    private final Features features;

    public final ITaskRetryPolicy receiveOnlyDepositProcessingRetryPolicy =
        new ExponentialTaskRetryPolicy().setDelay(Duration.ofSeconds(15))
            .setMaxDelay(Duration.ofMinutes(10))
            .setMaxCount(432); // ~72hrs

    @Qualifier("cached")
    private final BalanceClient balanceClient;

    @Qualifier("cached")
    private final ProfileClient cachedProfileClient;

    private final ISystemOptionService systemOptionService;

    @Bean
    public MessageBucket<String, byte[]> depositEventToMoveGroupExcessFundsWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "moveGroupExcessFunds",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            this::isEligibleForGroupExcessFundsCheck,
            this::depositEventToMoveGroupExcessFundsTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventToExcessMoneyWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "depositExcessMoney",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            evt -> holdLimitExcessMoneyEligibilityService.isDepositEligibleForExcessMoneyCheck(evt.getProfileId(), evt.getTarget().getAmount().getCurrency()),
            this::depositEventToExcessMoneyTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventToHoldLimitRemediationWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "depositHoldLimitExceeded",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            evt -> holdLimitExcessMoneyEligibilityService.isDepositEligibleForHoldLimitRemediation(evt.getProfileId(), evt.getTarget().getAmount().getCurrency()),
            this::depositEventToHoldLimitRemediationTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventNearHoldLimitWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "depositNearHoldLimit",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            evt -> isProfileNearHoldLimit(evt.getProfileId()),
            this::depositEventToNearHoldLimitTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventToReceiveOnlyDepositWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "receiveOnlyBalanceDeposit",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            this::shouldProcessDepositEvent,
            this::depositEventToReceiveOnlyTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventToThbAutoConversionWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "thbAutoConversion",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            this::isThbAutoConversionEvent,
            this::depositEventToThbAutoConversionTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventToStartJpyLimitTrackingActivityWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "depositEventToStartJpyLimitTrackingActivity",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            evt -> shouldStartJpyLimitTrackingActivity.execute(evt.getProfileId()),
            this::depositEventToStartJpyLimitTrackingActivityParamProvider
        );
    }

    @Bean
    public ITaskHandler depositEventTaskHandler(ReceiveOnlyDepositTaskProcessor receiveOnlyDepositTaskProcessor) {
        return taskConfigurationHelper.buildTaskHandler(
            task -> TaskType.RECEIVE_ONLY_DEPOSIT.name().equals(task.getType()),
            receiveOnlyDepositTaskProcessor,
            receiveOnlyDepositProcessingRetryPolicy
        );
    }

    @Bean
    public ITaskHandler autoTransferEventReplayHandler(AutoTransferCreatedEventReplayProcessor autoTransferCreatedEventReplayProcessor) {
        return taskConfigurationHelper.buildTaskHandler(REPLAY_AUTO_TRANSFER_CREATED_EVENT.name(), autoTransferCreatedEventReplayProcessor);
    }

    @Bean
    public ITaskHandler thbAutoConversionTaskHandler(ThbAutoConversionTaskProcessor thbAutoConversionTaskProcessor) {
        return taskConfigurationHelper.buildTaskHandler(
            TaskType.THB_AUTO_CONVERSION.name(),
            thbAutoConversionTaskProcessor
        );
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventToIneligibleReceiveAutoRefundWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "depositEventToIneligibleBalance",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            ineligibleDepositShouldAutoRefund::isIneligibleForDepositIntoBalance,
            this::depositEventToIneligibleReceiveAutoRefundTaskParamProvider
        );
    }

    private boolean isEligibleForGroupExcessFundsCheck(DepositEvent depositEvent) {
        Long profileId = depositEvent.getProfileId();
        Long balanceId = depositEvent.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) depositEvent.getTarget()).getBalanceId()
            : null;
        Long groupId = depositEvent.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) depositEvent.getTarget()).getGroupId()
            : null;
        return getGroupLimit.hasGroupExcessFunds(profileId, balanceId, groupId);
    }

    private boolean shouldProcessDepositEvent(DepositEvent depositEvent) {
        try {
            return BorderlessDepositUtil.getTransferIdFromDepositEvent(depositEvent).isPresent()
                && isReceiveOnlyProfile(depositEvent.getProfileId());
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private boolean isThbAutoConversionEvent(DepositEvent depositEvent) {
        Long profileId = depositEvent.getProfileId();

        if (!features.isEnabledForProfile(TH_MCA_ENABLED, profileId)) {
            return false;
        }

        if (SiteCurrency.THB.equals(depositEvent.getTarget().getAmount().getCurrency())) {
            log.info("Deposit event for profileId: {} is THB, skipping THB auto-conversion", depositEvent.getProfileId());
            return false;
        }

        return isProfileEligibleForThbAutoConversion(depositEvent, profileId);
    }

    private boolean isProfileEligibleForThbAutoConversion(DepositEvent depositEvent, Long profileId) {
        Profile profile = cachedProfileClient.getProfileById(profileId);

        //TODO: remove this check after customer migrations to TH license https://transferwise.atlassian.net/browse/APEX-1743
        LocalDate profileCreatedDate = profile.getCreatedAt().toLocalDate();
        if (profileCreatedDate.isBefore(THAILAND_MCA_ONBOARDING_CLOSURE_DATE)) {
            return false;
        }

        String profileCountry = profile.getAddress().getCountryIso3Code();
        ProfileType profileType = profile.getType();

        boolean isProfileAddressInTh = Country.TH.countryISO3code().equalsIgnoreCase(profileCountry);
        boolean isPersonalProfile = ProfileType.PERSONAL.equals(profileType);

        if (!isProfileAddressInTh || !isPersonalProfile) {
            return false;
        }

        Optional<TransferDto> maybeTransferDto = getTransferIdFromDepositEvent(depositEvent)
            .flatMap(transferClient::findById);

        if (maybeTransferDto.isEmpty()) {
            log.warn("Could not find corresponding transfer for Deposit event for TH profile with profileId: {}, skipping THB auto-conversion", depositEvent.getProfileId());
            return false;
        }

        TransferDto transferDto = maybeTransferDto.get();

        boolean isWiseToWiseTransfer = BorderlessDepositUtil.transferContainsAttribute(transferDto, INITIATION_FLOW_EXTERNAL_API) && !transferDto.getProfileId().equals(depositEvent.getProfileId());
        boolean isBalanceIncomingDeposit = BorderlessDepositUtil.transferContainsAttribute(transferDto, INITIATION_FLOW_BALANCE_INCOMING_DEPOSIT);
        // bill split
        boolean isWiseAccountCheckout = BorderlessDepositUtil.transferContainsAttribute(transferDto, INITIATION_FLOW_WISE_ACCOUNT_CHECKOUT);

        return isWiseToWiseTransfer || isBalanceIncomingDeposit || isWiseAccountCheckout;
    }

    private boolean isReceiveOnlyProfile(Long profileId) {
        try {
            return balanceClient.isProfileReceiveOnlyEligible(profileId);
        } catch (Exception ex) {
            log.error("Unable to check if profile is RECEIVE_ONLY. profile-id:{} error:{}", profileId, ex.getMessage(), ex);
            // for r.INR we will have extra checks down the line. So in case of error - safe to just create the task.
            return true;
        }
    }

    private boolean isProfileNearHoldLimit(Long profileId) {
        return nearHoldLimit.isProfileNearHoldLimit(profileId);
    }

    private UUID eventIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("receive-only-deposit-wkp-" + event.getStepId()).getBytes());
    }

    private UUID thbAutoConversionEventIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("thb-auto-conversion-wkp-" + event.getStepId()).getBytes());
    }

    private UUID excessMoneyEventIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("excess-money-deposit-" + event.getStepId()).getBytes());
    }

    private UUID moveGroupExcessFundsEventIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("move-group-excess-funds-" + event.getStepId()).getBytes());
    }

    private UUID holdLimitRemediationIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("hold-limit-remediation-" + event.getStepId()).getBytes());
    }

    private UUID nearHoldLimitEventIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("near-hold-limit-deposit-" + event.getStepId()).getBytes());
    }

    private UUID ineligibleDepositAutoRefundIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("ineligible-deposit-auto-refund-" + event.getStepId()).getBytes());
    }

    private MoveGroupExcessFundCommand getMoveGroupExcessFundCommandFromDepositEvent(DepositEvent event) {
        Long balanceId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getBalanceId()
            : null;
        Long groupId = event.getTarget() instanceof BalanceLedgerEntryValue
            ? ((BalanceLedgerEntryValue) event.getTarget()).getGroupId()
            : null;
        return new MoveGroupExcessFundCommand(event.getProfileId(), balanceId, groupId);
    }

    private ExcessMoneyCheckCommand getExcessMoneyCheckCommandFromDepositEvent(DepositEvent event) {
        SiteCurrency excessMoneyCheckCommandCurrency = event.getTarget().getAmount().getCurrency();
        return new ExcessMoneyCheckCommand(event.getProfileId(), excessMoneyCheckCommandCurrency, event.getCreationTime());
    }

    private StartHoldLimitRemediationCommand getStartHoldLimitRemediationCommandFromDepositEvent(DepositEvent event) {
        BalanceLedgerEntryValue target = event.getTarget() instanceof BalanceLedgerEntryValue
            ? (BalanceLedgerEntryValue) event.getTarget()
            : null;

        String reservationIdempotencyId = "deposit-event-" + event.getTransactionId();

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

    private NearHoldLimitCommand getNearHoldLimitCommandFromDepositEvent(DepositEvent event) {
        return new NearHoldLimitCommand(event.getProfileId());
    }

    private WkpTwTaskParams<Object> depositEventToMoveGroupExcessFundsTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.MOVE_GROUP_EXCESS_FUND.name())
            .uniqueId(moveGroupExcessFundsEventIdProviderWkp(event))
            .taskPayload(getMoveGroupExcessFundCommandFromDepositEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> depositEventToExcessMoneyTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.EXCESS_MONEY_CHECK.name())
            .uniqueId(excessMoneyEventIdProviderWkp(event))
            .taskPayload(getExcessMoneyCheckCommandFromDepositEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> depositEventToHoldLimitRemediationTaskParamProvider(DepositEvent event) {
        var command = getStartHoldLimitRemediationCommandFromDepositEvent(event);
        var profile = profileService.getProfileById(event.getProfileId());
        return WkpTwTaskParams.builder()
            .taskType(ExcessMoneyUtil.getRemediationTaskType(profile))
            .uniqueId(holdLimitRemediationIdProviderWkp(event))
            .taskPayload(command)
            .build();
    }

    private WkpTwTaskParams<Object> depositEventToNearHoldLimitTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.NEAR_HOLD_LIMIT.name())
            .uniqueId(nearHoldLimitEventIdProviderWkp(event))
            .taskPayload(getNearHoldLimitCommandFromDepositEvent(event))
            .delay(Duration.ofDays(1L)) // 24 hours
            .build();
    }

    private WkpTwTaskParams<Object> depositEventToReceiveOnlyTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.RECEIVE_ONLY_DEPOSIT.name())
            .uniqueId(eventIdProviderWkp(event))
            .taskPayload(event)
            .build();
    }

    private WkpTwTaskParams<Object> depositEventToThbAutoConversionTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.THB_AUTO_CONVERSION.name())
            .uniqueId(thbAutoConversionEventIdProviderWkp(event))
            .taskPayload(getThbAutoConversionCommandFromDepositEvent(event))
            .delay(Duration.ofSeconds(1L)) // to ensure deposit shows up before conversion in the frontend
            .build();
    }

    private ThbAutoConversionCommand getThbAutoConversionCommandFromDepositEvent(DepositEvent event) {
        Profile profile = cachedProfileClient.getProfileById(event.getProfileId());
        BalanceLedgerEntryValue target = event.getTarget() instanceof BalanceLedgerEntryValue balanceLedgerEntryValue
            ? balanceLedgerEntryValue
            : null;

        Long balanceId = target != null ? target.getBalanceId() : null;
        if (balanceId == null) {
            log.warn("Balance ID is null for deposit event for profileId: {}, stepId: {}", event.getProfileId(), event.getStepId());
        }

        return new ThbAutoConversionCommand(
            event.getProfileId(),
            profile.getUserId(),
            balanceId,
            event.getTarget().getAmount().getValue(),
            event.getTarget().getAmount().getCurrency(),
            event.getChannel().getReferenceId(),
            event.getStepId(),
            event.getCreationTime()
        );
    }

    private WkpTwTaskParams<Object> depositEventToStartJpyLimitTrackingActivityParamProvider(DepositEvent event) {
        StartJpyLimitTrackingActivityCommand command = new StartJpyLimitTrackingActivityCommand(event.getProfileId(), event.getCreationTime(), event.getTransactionId(), event.getStepId());

        return WkpTwTaskParams.builder()
            .taskType(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name())
            .uniqueId(UUID.nameUUIDFromBytes(("deposit-start-jpy-limit-limit-activity-tracking" + event.getStepId()).getBytes()))
            .taskPayload(command)
            .build();
    }

    private WkpTwTaskParams<Object> depositEventToIneligibleReceiveAutoRefundTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.INELIGIBLE_DEPOSIT_AUTO_REFUND.name())
            .uniqueId(ineligibleDepositAutoRefundIdProviderWkp(event))
            .taskPayload(event)
            .build();
    }
}
