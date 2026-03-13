package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.model.ProcessInvestmentStateChangeForHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
import com.transferwise.balance.investments.api.event.InvestedBalanceInvestmentStateChangeEvent;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class InvestedBalanceInvestmentStateChangeEventHandlingConfiguration {

    private static final List<Country> INVESTED_BALANCE_SUPPORTING_COUNTRY = List.of(Country.SG);
    private static final SiteCurrency INVESTED_BALANCE_SUPPORTING_COUNTRY_CURRENCY = SiteCurrency.SGD;
    private static final List<Country> DIVESTED_BALANCE_SUPPORTED_COUNTRY = List.of(Country.SG, Country.MY);
    private static final String NOT_INVESTED = "NOT_INVESTED";
    private static final String INVESTED = "INVESTED";
    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final TaskConfigurationHelper taskConfigurationHelper;
    private final Features features;

    @Bean
    public MessageBucket<String, byte[]> investmentStateChangeEventWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "balanceInvestmentStateChange",
            KafkaTopics.INVESTMENT_STATE_CHANGE,
            InvestedBalanceInvestmentStateChangeEvent.class,
            this::shouldProcessInvestedStateChangeEvent,
            this::investmentStateChangeTaskParamProvider
        );
    }

    private boolean shouldProcessInvestedStateChangeEvent(InvestedBalanceInvestmentStateChangeEvent event) {
        Profile profile = profileClient.getProfileById(event.getProfileId());
        boolean profileCountrySupportsAssets = profileCountrySupportsAssets(profile);
        log.info("[InvestedBalanceInvestmentStateChangeEventHandlingConfiguration] profileCountrySupportsAssets {} for profile {} with newState {}",
            profileCountrySupportsAssets, event.getProfileId(), event.getNewState());
        if (Country.SG.countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code())
            && ExcessMoneyUtil.isProfileEnabledForSgHoldLimitRemediation(profile, features)) {
            return false;
        }
        return profileCountrySupportsAssets
            && (event.getNewState().equals(INVESTED)
            || event.getNewState().equals(NOT_INVESTED));
    }

    private boolean profileCountrySupportsAssets(Profile profile) {
        Optional<Country> profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code());
        log.info("[InvestedBalanceInvestmentStateChangeEventHandlingConfiguration] profileCountry is {} for profileId {}", profileCountry, profile.getId());
        return profileCountry.isPresent() && INVESTED_BALANCE_SUPPORTING_COUNTRY.contains(profileCountry.get());
    }

    private boolean profileCountrySupportsDivestment(Profile profile) {
        Optional<Country> profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code());
        log.info("[InvestedBalanceInvestmentStateChangeEventHandlingConfiguration] profileCountry is {} for profileId {}  for divestment", profileCountry, profile.getId());
        return profileCountry.isPresent() && DIVESTED_BALANCE_SUPPORTED_COUNTRY.contains(profileCountry.get());
    }

    private ExcessMoneyCheckCommand getExcessMoneyCheckCommandFromInvestedBalanceInvestmentStateChangeEvent(InvestedBalanceInvestmentStateChangeEvent event) {
        log.info("[InvestedBalanceInvestmentStateChangeEvent] creating excessMoneyCommand with the following: profileId {}, eventTime {}, eventCurrency {}",
            event.getProfileId(), event.getChangedAt(), INVESTED_BALANCE_SUPPORTING_COUNTRY_CURRENCY);
        return new ExcessMoneyCheckCommand(event.getProfileId(), INVESTED_BALANCE_SUPPORTING_COUNTRY_CURRENCY, event.getChangedAt());
    }

    private BalanceLimitActivationCommand getBalanceLimitActivationCommandFromInvestedBalanceInvestmentStateChangeEvent(InvestedBalanceInvestmentStateChangeEvent event) {
        log.info("[InvestedBalanceInvestmentStateChangeEvent] creating BalanceLimitActivationCommand with the following: profileId {}",
            event.getProfileId());
        return new BalanceLimitActivationCommand(event.getProfileId());
    }

    private UUID investmentStateChangeUniqueIdProvider(InvestedBalanceInvestmentStateChangeEvent event, String prefix) {
        return UUID.nameUUIDFromBytes((prefix + event.getProfileId() + event.getBalanceId() + event.getChangedAt()).getBytes());
    }

    private WkpTwTaskParams<Object> investmentStateChangeTaskParamProvider(InvestedBalanceInvestmentStateChangeEvent event) {
        if (event.getNewState().equals(NOT_INVESTED)) {
            return WkpTwTaskParams.builder()
                .taskType(TaskType.EXCESS_MONEY_CHECK.name())
                .uniqueId(investmentStateChangeUniqueIdProvider(event, "excess-money-"))
                .taskPayload(getExcessMoneyCheckCommandFromInvestedBalanceInvestmentStateChangeEvent(event))
                .build();
        }

        return WkpTwTaskParams.builder()
            .taskType(TaskType.BALANCE_LIMIT_ACTIVATION.name())
            .uniqueId(investmentStateChangeUniqueIdProvider(event, "mca-activation-"))
            .taskPayload(getBalanceLimitActivationCommandFromInvestedBalanceInvestmentStateChangeEvent(event))
            .build();
    }

    @Bean
    public MessageBucket<String, byte[]> investmentStateChangeEventHoldLimitRemediationWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "balanceInvestmentStateChangeHoldLimitRemediation",
            KafkaTopics.INVESTMENT_STATE_CHANGE,
            InvestedBalanceInvestmentStateChangeEvent.class,
            this::shouldProcessHoldLimitRemediation,
            this::holdLimitRemediationTaskParamProvider
        );
    }

    private boolean shouldProcessHoldLimitRemediation(InvestedBalanceInvestmentStateChangeEvent event) {
        Profile profile = profileClient.getProfileById(event.getProfileId());
        if (!profileCountrySupportsDivestment(profile)) {
            return false;
        }
        if (Country.SG.countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code()) &&
            !ExcessMoneyUtil.isProfileEnabledForSgHoldLimitRemediation(profile, features)) {
            return false;
        }
        return event.getNewState().equals(NOT_INVESTED) || (event.getNewState().equals(INVESTED));
    }

    private ProcessInvestmentStateChangeForHoldLimitRemediationCommand getProcessInvestmentStateChangeForHoldLimitRemediationCommandFromEvent(InvestedBalanceInvestmentStateChangeEvent event) {
        log.info("[InvestmentStateChangeEvent] creating ProcessInvestmentStateChangeForHoldLimitRemediationCommand with profileId {}, balanceId {}, newState {}, changedAt {}",
            event.getProfileId(), event.getBalanceId(), event.getNewState(), event.getChangedAt());
        return new ProcessInvestmentStateChangeForHoldLimitRemediationCommand(
            event.getProfileId(),
            event.getBalanceId(),
            event.getNewState(),
            event.getChangedAt()
        );
    }

    private WkpTwTaskParams<Object> holdLimitRemediationTaskParamProvider(InvestedBalanceInvestmentStateChangeEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.PROCESS_INVESTMENT_STATE_CHANGE_FOR_HOLD_LIMIT_REMEDIATION.name())
            .uniqueId(investmentStateChangeUniqueIdProvider(event, "process-investment-state-change-"))
            .taskPayload(getProcessInvestmentStateChangeForHoldLimitRemediationCommandFromEvent(event))
            .build();
    }
}
