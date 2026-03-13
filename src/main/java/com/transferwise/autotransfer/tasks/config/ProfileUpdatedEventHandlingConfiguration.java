package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.model.grouplimit.ProfileGroupExcessFundCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.ProfileCreatedEvent;
import com.transferwise.profile.interfaces.ProfileEvent;
import com.transferwise.profile.interfaces.ProfileUpdatedEvent;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class ProfileUpdatedEventHandlingConfiguration {

    private final ISystemOptionService systemOptionService;
    private final TaskConfigurationHelper taskConfigurationHelper;
    private final ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor receiveOnlyProfileAddressCountryUpdatedTaskProcessor;

    @Qualifier("cached")
    private final BalanceClient balanceClient;
    private final BalanceLimitService balanceLimitService;
    private final GetExcessMoney getExcessMoney;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
    private final GetGroupLimit getGroupLimit;
    private final Features features;

    private static final String ADDRESS_COUNTRY_PROPERTY_NAME = "address.country";
    private static final List<Country> HOLD_LIMIT_INTERESTED_ADDRESS_COUNTRY_LIST = List.of(Country.MY, Country.SG);
    private static final Map<Country, SiteCurrency> DEPOSIT_CURRENCY_BY_COUNTRY = Map.of(Country.MY, SiteCurrency.MYR, Country.SG, SiteCurrency.SGD);

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventExcessMoneyWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "profileUpdatedExcessMoney",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            evt -> isAddressChange(evt) && shouldProcessExcessMoney((ProfileUpdatedEvent) evt),
            this::profileUpdatedExcessMoneyTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventHoldLimitRemediationWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "profileUpdatedHoldLimitRemediation",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            evt -> isAddressChange(evt) && shouldProcessHoldLimitRemediation((ProfileUpdatedEvent) evt),
            this::profileUpdatedHoldLimitRemediationTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventMoveGroupExcessFundsWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "profileUpdatedEventMoveGroupExcessFunds",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            evt -> isAddressChange(evt) && hasGroupExcessFunds(evt),
            this::profileUpdatedEventProfileGroupExcessFundsTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventMCAActivationWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "profileUpdatedMcaActivation",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            evt -> isAddressChange(evt) && shouldProcessMcaActivationTask((ProfileUpdatedEvent) evt),
            this::profileUpdatedMcaActivationTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventHoldLimitReservationReleaseWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "profileUpdatedHoldLimitReservationRelease",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            evt -> isAddressChange(evt) && shouldProcessReservationRelease((ProfileUpdatedEvent) evt),
            this::profileUpdatedReservationReleaseTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventWkpToTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "receiveOnlyProfileUpdated",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            this::isInterestedInEvent,
            this::profileUpdatedReceiveOnlyTaskParamProvider
        );
    }

    @Bean
    public ITaskHandler receiveOnlyProfileAddressCountryUpdatedTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(
            task -> TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name().equals(task.getType()), receiveOnlyProfileAddressCountryUpdatedTaskProcessor
        );
    }

    private boolean hasGroupExcessFunds(ProfileEvent event) {
        var updateEvent = (ProfileUpdatedEvent) event;
        return getGroupLimit.hasGroupExcessFunds(updateEvent.getNewProfile().getId());
    }

    private boolean isInterestedInEvent(ProfileEvent event) {
        if (!systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK, false)) {
            return false;
        }

        return Optional.ofNullable(event)
            .filter(evt -> ProfileUpdatedEvent.class.isAssignableFrom(evt.getClass()))
            .map(ProfileUpdatedEvent.class::cast)
            .filter(profileUpdatedEvent -> {
                List<String> updatedPropertyNames = profileUpdatedEvent.getUpdatedPropertyNames();

                // check if address was updated & profile has receive only eligibility
                return CollectionUtils.isNotEmpty(updatedPropertyNames) && updatedPropertyNames.contains(ADDRESS_COUNTRY_PROPERTY_NAME) && isReceiveOnlyProfile(profileUpdatedEvent.getAggregateId());
            })
            .isPresent();
    }

    private boolean isReceiveOnlyProfile(Long profileId) {
        try {
            return balanceClient.isProfileReceiveOnlyEligible(profileId);
        } catch (Exception ex) {
            log.error("Unable to check if profile is RECEIVE_ONLY for profileId={}", profileId, ex);
            // will return true to be on the safer side since this is compliance related, the only side effect is slack messages being sent wrongly
            return true;
        }
    }

    private boolean isAddressChange(ProfileEvent profileEvent) {
        if (!(profileEvent instanceof ProfileUpdatedEvent event)) {
            return false;
        }

        List<String> updatedPropertyNames = event.getUpdatedPropertyNames();
        Optional<Country> oldAddressCountry = Country.findByIso3Code(event.getOldProfile().getAddress().getCountryIso3Code());
        Optional<Country> newAddressCountry = Country.findByIso3Code(event.getNewProfile().getAddress().getCountryIso3Code());

        log.info("[ProfileUpdatedEventConsumer] oldAddressCountry {}, newAddressCountry {}, updatedPropertyNames {}",
            oldAddressCountry, newAddressCountry, updatedPropertyNames);

        return CollectionUtils.isNotEmpty(updatedPropertyNames) &&
            updatedPropertyNames.contains(ADDRESS_COUNTRY_PROPERTY_NAME) &&
            oldAddressCountry.isPresent() && newAddressCountry.isPresent() &&
            !Objects.equals(oldAddressCountry.get(), newAddressCountry.get());
    }

    public boolean shouldProcessHoldLimitRemediation(ProfileUpdatedEvent event) {
        Optional<Country> newAddressCountry = Country.findByIso3Code(event.getNewProfile().getAddress().getCountryIso3Code());
        boolean isRelevantAddressChange = HOLD_LIMIT_INTERESTED_ADDRESS_COUNTRY_LIST.contains(newAddressCountry.get());
        if (isRelevantAddressChange) {
            Optional<ExcessMoney> excessMoney = getExcessMoney.execute(event.getNewProfile().getId(), DEPOSIT_CURRENCY_BY_COUNTRY.get(newAddressCountry.get()));
            if (excessMoney.isEmpty()) {
                return false;
            }
            if (Country.SG == newAddressCountry.get()) {
                return ExcessMoneyUtil.isProfileEnabledForSgHoldLimitRemediation(event.getNewProfile(), features);
            }
            return true;
        }
        return false;
    }

    public boolean shouldProcessReservationRelease(ProfileUpdatedEvent event) {
        Optional<Country> newAddressCountry = Country.findByIso3Code(event.getNewProfile().getAddress().getCountryIso3Code());
        Optional<Country> oldAddressCountry = Country.findByIso3Code(event.getOldProfile().getAddress().getCountryIso3Code());
        boolean isRelevantAddressChange = HOLD_LIMIT_INTERESTED_ADDRESS_COUNTRY_LIST.contains(oldAddressCountry.get()) && !HOLD_LIMIT_INTERESTED_ADDRESS_COUNTRY_LIST.contains(newAddressCountry.get());
        if (isRelevantAddressChange) {
            // This should be safe without feature check as it is based on presence of hold limit record which is only for profiles with feature enabled
            return !holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(event.getNewProfile().getId()).isEmpty();
        }
        return false;
    }

    public boolean shouldProcessExcessMoney(ProfileUpdatedEvent event) {
        Optional<Country> newAddressCountry = Country.findByIso3Code(event.getNewProfile().getAddress().getCountryIso3Code());
        if (newAddressCountry.isEmpty()) {
            return false;
        }
        if (Country.SG == newAddressCountry.get()) {
            return !ExcessMoneyUtil.isProfileEnabledForSgHoldLimitRemediation(event.getNewProfile(), features);
        }
        return Country.JP.equals(newAddressCountry.get());
    }

    public boolean shouldProcessMcaActivationTask(ProfileUpdatedEvent event) {
        return balanceLimitService.shouldMcaActivate(event.getOldProfile().getId());
    }

    private UUID excessMoneyUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "excess-money-");
    }

    private UUID holdLimitRemediationUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "hold-limit-remediation-");
    }

    private UUID mcaActivationUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "mca-activation-");
    }

    private UUID receiveOnlyProfileUpdatedUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "receive-only-");
    }

    private UUID holdLimitReservationReleaseUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "hold-limit-reservation-release-");
    }

    private UUID profileUpdatedUniqueIdProvider(ProfileEvent event, String prefix) {
        if (event instanceof ProfileUpdatedEvent updateEvent) {
            return UUID.nameUUIDFromBytes((
                prefix + updateEvent.getAggregateId() + "-"
                    + updateEvent.getNewProfile().getUpdatedAt() + "-"
                    + String.join(",", updateEvent.getUpdatedPropertyNames())
            ).getBytes());
        } else if (event instanceof ProfileCreatedEvent createEvent) {
            return UUID.nameUUIDFromBytes((prefix +
                createEvent.getProfileEventType() + "-" + createEvent.getProfile().getId()).getBytes());
        }
        return UUID.randomUUID();
    }

    private Optional<ExcessMoneyCheckCommand> getExcessMoneyCheckCommandFromProfileUpdatedEvent(ProfileEvent event) {
        var updateEvent = (ProfileUpdatedEvent) event;
        Long profileId = updateEvent.getOldProfile().getId();
        Instant eventTime = updateEvent.getNewProfile().getUpdatedAt().toInstant(ZoneOffset.UTC);
        Optional<Country> newAddressCountry = Country.findByIso3Code(updateEvent.getNewProfile().getAddress().getCountryIso3Code());
        if (newAddressCountry.isEmpty()) {
            return Optional.empty();
        }
        SiteCurrency eventCurrency = SiteCurrency.findByAlpha3Code(newAddressCountry.get().currencyCode());
        log.info("[ProfileUpdatedEventHandlingConfiguration] creating excessMoneyCommand with the following: profileId {}, eventTime {}, eventCurrency {}",
            profileId, eventTime, eventCurrency);

        boolean shouldImmediateDeactivate = balanceLimitService.profileEligibleForshouldDeactivateImmediately(profileId);

        return Optional.of(new ExcessMoneyCheckCommand(profileId, eventCurrency, eventTime, shouldImmediateDeactivate));
    }

    private BalanceLimitActivationCommand getBalanceLimitActivationCommandFromProfileUpdatedEvent(ProfileEvent event) {
        var updateEvent = (ProfileUpdatedEvent) event;
        log.info("[ProfileUpdatedEventHandlingConfiguration] creating BalanceLimitActivationCommand with the following: profileId {}",
            updateEvent.getOldProfile().getId());
        return new BalanceLimitActivationCommand(updateEvent.getOldProfile().getId());
    }

    private HoldLimitReservationReleaseCommand getHoldLimitReservationReleaseCommandFromProfileUpdatedEvent(ProfileEvent event){
        var updateEvent = (ProfileUpdatedEvent) event;
        log.info("[ProfileUpdatedEventHandlingConfiguration] creating HoldLimitReservationReleaseCommand with the following: profileId {}", updateEvent.getNewProfile().getId());
        return new HoldLimitReservationReleaseCommand(updateEvent.getNewProfile().getId(), HoldLimitReservationReleaseCommand.ReleaseReason.ADDRESS_CHANGE);
    }

    private Optional<StartHoldLimitRemediationCommand> getStartHoldLimitRemediationCommandFromProfileUpdatedEvent(ProfileEvent event) {
        var updateEvent = (ProfileUpdatedEvent) event;
        Long profileId = updateEvent.getNewProfile().getId();
        Optional<Country> newAddressCountry = Country.findByIso3Code(updateEvent.getNewProfile().getAddress().getCountryIso3Code());
        if (newAddressCountry.isEmpty()) {
            return Optional.empty();
        }

        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, DEPOSIT_CURRENCY_BY_COUNTRY.get(newAddressCountry.get()));
        if (excessMoney.isEmpty()) {
            return Optional.empty();
        }

        String reservationIdempotencyId = "profile-update-event-" + profileId + updateEvent.getNewProfile().getUpdatedAt();
        return Optional.of(new StartHoldLimitRemediationCommand(profileId,
            excessMoney.get().getExcessAmount().getValue(),
            excessMoney.get().getExcessAmount().getCurrency(),
            null,
            null,
            null,
            reservationIdempotencyId
            ));
    }

    private ProfileGroupExcessFundCommand getProfileGroupExcessFundCommandFromProfileUpdatedEvent(ProfileEvent event){
        return new ProfileGroupExcessFundCommand(((ProfileUpdatedEvent) event).getNewProfile().getId());
    }

    private WkpTwTaskParams<Object> profileUpdatedEventProfileGroupExcessFundsTaskParamProvider(ProfileEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.PROFILE_GROUP_EXCESS_FUND.name())
            .uniqueId(profileUpdatedUniqueIdProvider(event, "profile-group-excess-funds-"))
            .taskPayload(getProfileGroupExcessFundCommandFromProfileUpdatedEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> profileUpdatedMcaActivationTaskParamProvider(ProfileEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.BALANCE_LIMIT_ACTIVATION.name())
            .uniqueId(mcaActivationUniqueIdProvider(event))
            .taskPayload(getBalanceLimitActivationCommandFromProfileUpdatedEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> profileUpdatedHoldLimitRemediationTaskParamProvider(ProfileEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(ExcessMoneyUtil.getRemediationTaskType(((ProfileUpdatedEvent) event).getNewProfile()))
            .uniqueId(holdLimitRemediationUniqueIdProvider(event))
            .taskPayload(getStartHoldLimitRemediationCommandFromProfileUpdatedEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> profileUpdatedReservationReleaseTaskParamProvider(ProfileEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name())
            .uniqueId(holdLimitReservationReleaseUniqueIdProvider(event))
            .taskPayload(getHoldLimitReservationReleaseCommandFromProfileUpdatedEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> profileUpdatedExcessMoneyTaskParamProvider(ProfileEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.EXCESS_MONEY_CHECK.name())
            .uniqueId(excessMoneyUniqueIdProvider(event))
            .taskPayload(getExcessMoneyCheckCommandFromProfileUpdatedEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> profileUpdatedReceiveOnlyTaskParamProvider(ProfileEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name())
            .uniqueId(receiveOnlyProfileUpdatedUniqueIdProvider(event))
            .taskPayload(event)
            .build();
    }
}
