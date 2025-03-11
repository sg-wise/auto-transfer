package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor;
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
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class ProfileUpdatedEventHandlingConfiguration {

    private final ISystemOptionService systemOptionService;
    private final TaskConfigurationHelper taskConfigurationHelper;
    private final ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor receiveOnlyProfileAddressCountryUpdatedTaskProcessor;

    @Qualifier("cached")
    private final BalanceClient balanceClient;
    private final Features features;
    private final BalanceLimitService balanceLimitService;

    private static final String ADDRESS_COUNTRY_PROPERTY_NAME = "address.country";
    private static final List<Country> INTERESTED_ADDRESS_COUNTRY_LIST = List.of(Country.SG, Country.MY, Country.JP);
    private static final String PROFILE_UPDATED_EVENT_REACTIVATION_CHECK = "profile_updated_event_reactivation_check";
    private static final String PROFILE_UPDATED_EVENT_IMMEDIATE_DEACTIVATION_TRIGGERED = "profile_updated_event_immediate_deactivation_triggered";

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventExcessMoneyWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "profileUpdatedExcessMoney",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            this::shouldProcessExcessMoneyTask,
            this::profileUpdatedExcessMoneyTaskParamProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> profileUpdatedEventMCAActivationWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "profileUpdatedMcaActivation",
            KafkaTopics.PROFILE_UPDATED,
            ProfileEvent.class,
            this::shouldProcessMcaActivationTask,
            this::profileUpdatedMcaActivationTaskParamProvider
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

    private boolean isAddressChange(ProfileUpdatedEvent event) {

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

    private boolean shouldProcessExcessMoneyTask(ProfileEvent profileEvent) {
        if (!(profileEvent instanceof ProfileUpdatedEvent event)) {
            return false;
        }

        Optional<Country> newAddressCountry = Country.findByIso3Code(event.getNewProfile().getAddress().getCountryIso3Code());

        return isAddressChange(event) &&
            INTERESTED_ADDRESS_COUNTRY_LIST.contains(newAddressCountry.get());
    }

    public boolean shouldProcessMcaActivationTask(ProfileEvent profileEvent) {
        if (!(profileEvent instanceof ProfileUpdatedEvent event)) {
            return false;
        }

        return isAddressChange(event)
            && balanceLimitService.shouldMcaActivate(event.getOldProfile().getId())
            && features.assignForProfile(PROFILE_UPDATED_EVENT_REACTIVATION_CHECK, event.getOldProfile().getId());
    }

    private UUID excessMoneyUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "excess-money-");
    }

    private UUID mcaActivationUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "mca-activation-");
    }

    private UUID receiveOnlyProfileUpdatedUniqueIdProvider(ProfileEvent event) {
        return profileUpdatedUniqueIdProvider(event, "receive-only-");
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

        boolean shouldImmediateDeactivate = features.assignForProfile(PROFILE_UPDATED_EVENT_IMMEDIATE_DEACTIVATION_TRIGGERED, profileId)
            && balanceLimitService.profileEligibleForshouldDeactivateImmediately(profileId);

        return Optional.of(new ExcessMoneyCheckCommand(profileId, eventCurrency, eventTime, shouldImmediateDeactivate));
    }

    private BalanceLimitActivationCommand getBalanceLimitActivationCommandFromProfileUpdatedEvent(ProfileEvent event) {
        var updateEvent = (ProfileUpdatedEvent) event;
        log.info("[ProfileUpdatedEventHandlingConfiguration] creating BalanceLimitActivationCommand with the following: profileId {}",
            updateEvent.getOldProfile().getId());
        return new BalanceLimitActivationCommand(updateEvent.getOldProfile().getId());
    }

    private WkpTwTaskParams<Object> profileUpdatedMcaActivationTaskParamProvider(ProfileEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.BALANCE_LIMIT_ACTIVATION.name())
            .uniqueId(mcaActivationUniqueIdProvider(event))
            .taskPayload(getBalanceLimitActivationCommandFromProfileUpdatedEvent(event))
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
